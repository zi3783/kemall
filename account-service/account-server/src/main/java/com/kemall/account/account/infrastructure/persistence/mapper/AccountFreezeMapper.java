package com.kemall.account.account.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.account.infrastructure.persistence.entity.AccountFreezePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 冻结记录 Mapper。
 */
@Mapper
public interface AccountFreezeMapper extends BaseMapper<AccountFreezePO> {

    /**
     * 冻结记录行锁（核销/解冻固定入口）。
     */
    @Select("""
            SELECT * FROM account_freeze
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
            FOR UPDATE
            """)
    AccountFreezePO findByIdForUpdate(@Param("tenantId") long tenantId,
                                      @Param("shopId") long shopId,
                                      @Param("id") long id);

    @Select("""
            SELECT * FROM account_freeze
            WHERE tenant_id = #{tenantId} AND freeze_no = #{freezeNo}
            """)
    AccountFreezePO findByFreezeNo(@Param("tenantId") long tenantId,
                                   @Param("freezeNo") String freezeNo);

    /**
     * 按业务单查（uk_business_freeze）：冻结幂等定位。
     */
    @Select("""
            SELECT * FROM account_freeze
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND account_id = #{accountId}
              AND business_type = #{businessType} AND business_no = #{businessNo}
            """)
    AccountFreezePO findByBusiness(@Param("tenantId") long tenantId,
                                   @Param("shopId") long shopId,
                                   @Param("accountId") long accountId,
                                   @Param("businessType") String businessType,
                                   @Param("businessNo") String businessNo);
}
