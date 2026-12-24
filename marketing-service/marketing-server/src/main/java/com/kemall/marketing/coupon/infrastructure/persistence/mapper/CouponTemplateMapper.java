package com.kemall.marketing.coupon.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.CouponTemplatePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 优惠券模板 Mapper。
 *
 * <p>状态变更走条件更新（{@link #updateStatus}），影响行数=0 视为状态冲突（409）。</p>
 */
@Mapper
public interface CouponTemplateMapper extends BaseMapper<CouponTemplatePO> {

    @Select("""
            SELECT * FROM coupon_template
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND template_no = #{templateNo}
            """)
    CouponTemplatePO findByTemplateNo(@Param("tenantId") long tenantId,
                                      @Param("shopId") long shopId,
                                      @Param("templateNo") String templateNo);

    @Select("""
            SELECT * FROM coupon_template
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND template_no = #{templateNo}
            FOR UPDATE
            """)
    CouponTemplatePO findByTemplateNoForUpdate(@Param("tenantId") long tenantId,
                                               @Param("shopId") long shopId,
                                               @Param("templateNo") String templateNo);

    @Select("""
            SELECT * FROM coupon_template
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
            FOR UPDATE
            """)
    CouponTemplatePO findByIdForUpdate(@Param("tenantId") long tenantId,
                                       @Param("shopId") long shopId,
                                       @Param("id") long id);

    /**
     * 状态条件迁移：仅当当前状态在 expectedStatuses 内才更新，影响行数=0 视为并发冲突。
     */
    @Update("""
            UPDATE coupon_template
            SET status = #{targetStatus}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
              AND status IN (${expectedStatuses})
            """)
    int updateStatus(@Param("tenantId") long tenantId,
                     @Param("shopId") long shopId,
                     @Param("id") long id,
                     @Param("targetStatus") int targetStatus,
                     @Param("expectedStatuses") String expectedStatuses);
}
