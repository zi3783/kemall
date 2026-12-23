package com.kemall.account.account.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.account.infrastructure.persistence.entity.AccountPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 账户 Mapper。
 *
 * <p>五类余额条件更新是资金命令的唯一改余额入口：状态限定 + 余额守卫 + version
 * 三重保护原子生效（禁止负余额由 DB CHECK 与 SQL 守卫共同保证）。调用方必须已持有
 * 账户行锁（{@link #findByIdForUpdate}），行内并发串行化后 version 冲突即为防御性兜底。</p>
 */
@Mapper
public interface AccountMapper extends BaseMapper<AccountPO> {

    /**
     * 账户行锁（资金变动固定入口）。
     */
    @Select("""
            SELECT * FROM account
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
            FOR UPDATE
            """)
    AccountPO findByIdForUpdate(@Param("tenantId") long tenantId,
                                @Param("shopId") long shopId,
                                @Param("id") long id);

    /**
     * 按账户号查询（uk_account_no 全局唯一）。
     */
    @Select("""
            SELECT * FROM account
            WHERE tenant_id = #{tenantId} AND account_no = #{accountNo}
            """)
    AccountPO findByAccountNo(@Param("tenantId") long tenantId,
                              @Param("accountNo") String accountNo);

    /**
     * 入金（充值/退款/调增）：可用与总额同增；冻结(2)/正常(1)账户允许，关闭(3)拒绝。
     */
    @Update("""
            UPDATE account
            SET available_balance = available_balance + #{amount},
                total_balance = total_balance + #{amount},
                total_income = total_income + #{amount},
                version = version + 1, updated_at = #{now}
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
              AND status IN (1, 2) AND version = #{version}
            """)
    int creditBalance(@Param("tenantId") long tenantId,
                      @Param("shopId") long shopId,
                      @Param("id") long id,
                      @Param("amount") long amount,
                      @Param("version") long version,
                      @Param("now") LocalDateTime now);

    /**
     * 出金（扣款/调减）：仅正常账户，可用余额守卫（禁止负余额）。
     */
    @Update("""
            UPDATE account
            SET available_balance = available_balance - #{amount},
                total_balance = total_balance - #{amount},
                total_expense = total_expense + #{amount},
                version = version + 1, updated_at = #{now}
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
              AND status = 1 AND available_balance >= #{amount} AND version = #{version}
            """)
    int debitBalance(@Param("tenantId") long tenantId,
                     @Param("shopId") long shopId,
                     @Param("id") long id,
                     @Param("amount") long amount,
                     @Param("version") long version,
                     @Param("now") LocalDateTime now);

    /**
     * 冻结资金：可用转冻结、总额不变；仅正常账户，可用余额守卫。
     */
    @Update("""
            UPDATE account
            SET available_balance = available_balance - #{amount},
                frozen_balance = frozen_balance + #{amount},
                version = version + 1, updated_at = #{now}
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
              AND status = 1 AND available_balance >= #{amount} AND version = #{version}
            """)
    int freezeBalance(@Param("tenantId") long tenantId,
                      @Param("shopId") long shopId,
                      @Param("id") long id,
                      @Param("amount") long amount,
                      @Param("version") long version,
                      @Param("now") LocalDateTime now);

    /**
     * 核销冻结资金：冻结扣减、总额扣减；冻结/正常账户允许（资金已预占），冻结余额守卫。
     */
    @Update("""
            UPDATE account
            SET frozen_balance = frozen_balance - #{amount},
                total_balance = total_balance - #{amount},
                total_expense = total_expense + #{amount},
                version = version + 1, updated_at = #{now}
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
              AND status IN (1, 2) AND frozen_balance >= #{amount} AND version = #{version}
            """)
    int captureFrozenBalance(@Param("tenantId") long tenantId,
                             @Param("shopId") long shopId,
                             @Param("id") long id,
                             @Param("amount") long amount,
                             @Param("version") long version,
                             @Param("now") LocalDateTime now);

    /**
     * 解冻资金：冻结转回可用、总额不变；冻结/正常账户允许，冻结余额守卫。
     */
    @Update("""
            UPDATE account
            SET frozen_balance = frozen_balance - #{amount},
                available_balance = available_balance + #{amount},
                version = version + 1, updated_at = #{now}
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
              AND status IN (1, 2) AND frozen_balance >= #{amount} AND version = #{version}
            """)
    int releaseFrozenBalance(@Param("tenantId") long tenantId,
                             @Param("shopId") long shopId,
                             @Param("id") long id,
                             @Param("amount") long amount,
                             @Param("version") long version,
                             @Param("now") LocalDateTime now);
}
