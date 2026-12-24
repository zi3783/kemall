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

    @Select("""
            <script>
            SELECT * FROM coupon_template
            WHERE tenant_id = #{tenantId} AND id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    java.util.List<CouponTemplatePO> findByIds(@Param("tenantId") long tenantId,
                                               @Param("ids") java.util.Collection<Long> ids);

    @Select("""
            SELECT * FROM coupon_template
            WHERE tenant_id = #{tenantId} AND id = #{id}
            """)
    CouponTemplatePO findById(@Param("tenantId") long tenantId,
                              @Param("id") long id);

    /** 当前店铺可领取券总数（ACTIVE + 领取窗口内 + 有余量）。 */
    @Select("""
            SELECT COUNT(*) FROM coupon_template
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND status = 1
              AND receive_start_at <= #{now} AND receive_end_at > #{now}
              AND issued_count < total_count
            """)
    long countAvailable(@Param("tenantId") long tenantId,
                        @Param("shopId") long shopId,
                        @Param("now") java.time.LocalDateTime now);

    /** 当前店铺可领取券分页列表（ACTIVE + 领取窗口内 + 有余量）。 */
    @Select("""
            SELECT * FROM coupon_template
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND status = 1
              AND receive_start_at <= #{now} AND receive_end_at > #{now}
              AND issued_count < total_count
            ORDER BY id DESC
            LIMIT #{offset}, #{size}
            """)
    java.util.List<CouponTemplatePO> pageAvailable(@Param("tenantId") long tenantId,
                                                   @Param("shopId") long shopId,
                                                   @Param("now") java.time.LocalDateTime now,
                                                   @Param("offset") int offset,
                                                   @Param("size") int size);

    /**
     * 原子扣减库存：仅当 ACTIVE、领取窗口内、余量充足时 issued_count + 1，返回影响行数。
     */
    @Update("""
            UPDATE coupon_template
            SET issued_count = issued_count + 1, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
              AND status = 1 AND issued_count < total_count
              AND receive_start_at <= #{now} AND receive_end_at > #{now}
            """)
    int increaseIssuedCount(@Param("tenantId") long tenantId,
                            @Param("shopId") long shopId,
                            @Param("id") long id,
                            @Param("now") java.time.LocalDateTime now);
}
