package com.kemall.account.account.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.account.infrastructure.persistence.entity.AccountAdjustmentPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 手工调整单 Mapper。
 */
@Mapper
public interface AccountAdjustmentMapper extends BaseMapper<AccountAdjustmentPO> {

    /**
     * 调整单行锁（审批/执行防重复）。
     */
    @Select("""
            SELECT * FROM account_adjustment
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
            FOR UPDATE
            """)
    AccountAdjustmentPO findByIdForUpdate(@Param("tenantId") long tenantId,
                                          @Param("shopId") long shopId,
                                          @Param("id") long id);

    /**
     * 按调整单号查询（uk_adjustment_no 租户内唯一）。
     */
    @Select("""
            SELECT * FROM account_adjustment
            WHERE tenant_id = #{tenantId} AND adjustment_no = #{adjustmentNo}
            """)
    AccountAdjustmentPO findByAdjustmentNo(@Param("tenantId") long tenantId,
                                           @Param("adjustmentNo") String adjustmentNo);

    /**
     * 账户调整单列表（时间倒序；status 可空）。
     */
    @Select("""
            <script>
            SELECT * FROM account_adjustment
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND account_id = #{accountId}
            <if test="status != null">AND status = #{status}</if>
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit}
            </script>
            """)
    List<AccountAdjustmentPO> listByAccount(@Param("tenantId") long tenantId,
                                            @Param("shopId") long shopId,
                                            @Param("accountId") long accountId,
                                            @Param("status") Integer status,
                                            @Param("limit") int limit);
}
