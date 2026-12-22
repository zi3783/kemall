package com.kemall.account.account.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.account.infrastructure.persistence.entity.AccountPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 账户 Mapper。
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
}
