package com.kemall.account.account.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.account.infrastructure.persistence.entity.AccountTransactionPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 资金交易 Mapper。
 */
@Mapper
public interface AccountTransactionMapper extends BaseMapper<AccountTransactionPO> {

    @Select("""
            SELECT * FROM account_transaction
            WHERE tenant_id = #{tenantId} AND transaction_no = #{transactionNo}
            """)
    AccountTransactionPO findByTransactionNo(@Param("tenantId") long tenantId,
                                             @Param("transactionNo") String transactionNo);

    /**
     * 按业务事件查（uk_business_event）：重复记账幂等定位。
     */
    @Select("""
            SELECT * FROM account_transaction
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND account_id = #{accountId}
              AND business_type = #{businessType} AND business_event_no = #{businessEventNo}
              AND transaction_type = #{transactionType}
            """)
    AccountTransactionPO findByBusinessEvent(@Param("tenantId") long tenantId,
                                             @Param("shopId") long shopId,
                                             @Param("accountId") long accountId,
                                             @Param("businessType") String businessType,
                                             @Param("businessEventNo") String businessEventNo,
                                             @Param("transactionType") int transactionType);

    /**
     * 账户流水（时间倒序）。
     */
    @Select("""
            SELECT * FROM account_transaction
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND account_id = #{accountId}
            ORDER BY occurred_at DESC, id DESC
            LIMIT #{limit}
            """)
    List<AccountTransactionPO> listByAccount(@Param("tenantId") long tenantId,
                                             @Param("shopId") long shopId,
                                             @Param("accountId") long accountId,
                                             @Param("limit") int limit);
}
