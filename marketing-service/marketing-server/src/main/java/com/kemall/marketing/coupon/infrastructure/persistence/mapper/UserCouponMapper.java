package com.kemall.marketing.coupon.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.UserCouponPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 用户优惠券 Mapper。
 *
 * <p>状态迁移统一使用「条件更新 + 清空锁定字段」的原子语句，满足 DDL 的
 * chk_user_coupon_lock_fields / chk_user_coupon_revoked_fields 约束。</p>
 */
@Mapper
public interface UserCouponMapper extends BaseMapper<UserCouponPO> {

    @Select("""
            SELECT * FROM user_coupon
            WHERE tenant_id = #{tenantId} AND id = #{couponId}
            FOR UPDATE
            """)
    UserCouponPO findByIdForUpdate(@Param("tenantId") long tenantId,
                                   @Param("couponId") long couponId);

    @Select("""
            SELECT * FROM user_coupon
            WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND coupon_code = #{couponCode}
            """)
    UserCouponPO findByCouponCode(@Param("tenantId") long tenantId,
                                  @Param("userId") long userId,
                                  @Param("couponCode") String couponCode);

    @Select("""
            SELECT * FROM user_coupon
            WHERE tenant_id = #{tenantId} AND receive_request_id = #{receiveRequestId}
            """)
    UserCouponPO findByReceiveRequestId(@Param("tenantId") long tenantId,
                                        @Param("receiveRequestId") String receiveRequestId);

    /**
     * 管理端按券编码加锁读取：shopId 为空表示租户级可跨店铺撤销。
     */
    @Select("""
            <script>
            SELECT * FROM user_coupon
            WHERE tenant_id = #{tenantId} AND coupon_code = #{couponCode}
            <if test="shopId != null"> AND shop_id = #{shopId} </if>
            FOR UPDATE
            </script>
            """)
    UserCouponPO findByCouponCodeForUpdate(@Param("tenantId") long tenantId,
                                           @Param("shopId") Long shopId,
                                           @Param("couponCode") String couponCode);

    @Select("""
            SELECT COUNT(*) FROM user_coupon
            WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND template_id = #{templateId}
            """)
    int countByUserAndTemplate(@Param("tenantId") long tenantId,
                               @Param("userId") long userId,
                               @Param("templateId") long templateId);

    @Select("""
            <script>
            SELECT template_id AS templateId, COUNT(*) AS total
            FROM user_coupon
            WHERE tenant_id = #{tenantId} AND user_id = #{userId}
              AND template_id IN
              <foreach collection="templateIds" item="tid" open="(" separator="," close=")">#{tid}</foreach>
            GROUP BY template_id
            </script>
            """)
    List<TemplateReceiveCountPO> countGroupByTemplates(@Param("tenantId") long tenantId,
                                                       @Param("userId") long userId,
                                                       @Param("templateIds") Collection<Long> templateIds);

    @Select("""
            SELECT tenant_id AS tenantId, id AS couponId
            FROM user_coupon
            WHERE status IN (0, 1) AND valid_end_at <= #{now} AND id > #{cursorId}
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<ExpiredCouponRefPO> scanExpiredCandidates(@Param("cursorId") long cursorId,
                                                   @Param("now") LocalDateTime now,
                                                   @Param("limit") int limit);

    @Update("""
            UPDATE user_coupon
            SET status = 3, locked_order_no = NULL, locked_at = NULL, lock_expired_at = NULL, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND id = #{couponId} AND status IN (0, 1)
            """)
    int expire(@Param("tenantId") long tenantId,
               @Param("couponId") long couponId);

    @Update("""
            UPDATE user_coupon
            SET status = 4, revoked_at = #{revokedAt}, revoke_reason = #{revokeReason},
                locked_order_no = NULL, locked_at = NULL, lock_expired_at = NULL, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND id = #{couponId} AND status IN (0, 1)
            """)
    int revoke(@Param("tenantId") long tenantId,
               @Param("couponId") long couponId,
               @Param("revokedAt") LocalDateTime revokedAt,
               @Param("revokeReason") String revokeReason);
}
