package com.kemall.account.account.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.account.infrastructure.persistence.entity.AccountLedgerPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 不可变账本 Mapper（只插入与查询）。
 */
@Mapper
public interface AccountLedgerMapper extends BaseMapper<AccountLedgerPO> {

    /**
     * 单笔交易的账本明细（sequence_no 升序）。
     */
    @Select("""
            SELECT * FROM account_ledger
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND account_id = #{accountId}
              AND transaction_id = #{transactionId}
            ORDER BY sequence_no ASC
            """)
    List<AccountLedgerPO> listByTransaction(@Param("tenantId") long tenantId,
                                            @Param("shopId") long shopId,
                                            @Param("accountId") long accountId,
                                            @Param("transactionId") long transactionId);

    /**
     * 账户账本（时间倒序）。
     */
    @Select("""
            SELECT * FROM account_ledger
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND account_id = #{accountId}
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit}
            """)
    List<AccountLedgerPO> listByAccount(@Param("tenantId") long tenantId,
                                        @Param("shopId") long shopId,
                                        @Param("accountId") long accountId,
                                        @Param("limit") int limit);

    /**
     * 账户账本条数。
     */
    @Select("""
            SELECT COUNT(*) FROM account_ledger
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND account_id = #{accountId}
            """)
    long countByAccount(@Param("tenantId") long tenantId,
                        @Param("shopId") long shopId,
                        @Param("accountId") long accountId);

    /**
     * 账户账本分页（时间倒序；idx_account_time）。
     */
    @Select("""
            SELECT * FROM account_ledger
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND account_id = #{accountId}
            ORDER BY created_at DESC, id DESC
            LIMIT #{offset}, #{limit}
            """)
    List<AccountLedgerPO> pageByAccount(@Param("tenantId") long tenantId,
                                        @Param("shopId") long shopId,
                                        @Param("accountId") long accountId,
                                        @Param("offset") int offset,
                                        @Param("limit") int limit);
}
