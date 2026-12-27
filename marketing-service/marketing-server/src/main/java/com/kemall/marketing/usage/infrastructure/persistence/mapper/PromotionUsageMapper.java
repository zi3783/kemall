package com.kemall.marketing.usage.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.usage.infrastructure.persistence.entity.PromotionUsagePO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 营销权益使用记录 Mapper。
 *
 * <p>状态迁移统一使用「条件更新」，满足 DDL 的 chk_promotion_usage_status_time 约束。</p>
 */
@Mapper
public interface PromotionUsageMapper extends BaseMapper<PromotionUsagePO> {

    /**
     * 单条 SQL 批量插入锁定记录（一次最多 40 行，避免逐条往返）。
     */
    @Insert("""
            <script>
            INSERT INTO promotion_usage
                (id, tenant_id, shop_id, usage_group_no, order_no, order_group_no,
                 promotion_type, promotion_id, rule_version, discount_amount,
                 status, locked_at, created_at, updated_at)
            VALUES
            <foreach collection="list" item="u" separator=",">
                (#{u.id}, #{u.tenantId}, #{u.shopId}, #{u.usageGroupNo}, #{u.orderNo}, #{u.orderGroupNo},
                 #{u.promotionType}, #{u.promotionId}, #{u.ruleVersion}, #{u.discountAmount},
                 1, #{u.lockedAt}, NOW(3), NOW(3))
            </foreach>
            </script>
            """)
    int batchInsert(@Param("list") List<PromotionUsagePO> list);

    @Select("""
            SELECT * FROM promotion_usage
            WHERE tenant_id = #{tenantId} AND order_no = #{orderNo}
            ORDER BY id ASC
            """)
    List<PromotionUsagePO> findByOrderNo(@Param("tenantId") long tenantId,
                                         @Param("orderNo") String orderNo);

    @Select("""
            SELECT * FROM promotion_usage
            WHERE tenant_id = #{tenantId} AND order_group_no = #{orderGroupNo}
            ORDER BY id ASC
            """)
    List<PromotionUsagePO> findByOrderGroupNo(@Param("tenantId") long tenantId,
                                              @Param("orderGroupNo") String orderGroupNo);

    @Select("""
            SELECT COUNT(*) FROM promotion_usage
            WHERE tenant_id = #{tenantId} AND order_group_no = #{orderGroupNo} AND status <> 2
            """)
    long countNotConfirmedByOrderGroup(@Param("tenantId") long tenantId,
                                       @Param("orderGroupNo") String orderGroupNo);

    @Select("""
            SELECT COUNT(*) FROM promotion_usage
            WHERE tenant_id = #{tenantId} AND order_group_no = #{orderGroupNo} AND status = 1
            """)
    long countLockedByOrderGroup(@Param("tenantId") long tenantId,
                                 @Param("orderGroupNo") String orderGroupNo);

    /**
     * 券维度的有效使用记录数（status IN (1,2) = 锁定/已确认）。
     *
     * <p>用于子订单精确释放：仅当券已无任何有效使用记录时才解锁。</p>
     */
    @Select("""
            SELECT COUNT(*) FROM promotion_usage
            WHERE tenant_id = #{tenantId} AND promotion_type = 2 AND promotion_id = #{couponId}
              AND status IN (1, 2)
            """)
    long countActiveByCoupon(@Param("tenantId") long tenantId,
                             @Param("couponId") long couponId);

    @Update("""
            UPDATE promotion_usage
            SET status = 2, confirmed_at = #{confirmedAt}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND order_no = #{orderNo} AND status = 1
            """)
    int confirmByOrderNo(@Param("tenantId") long tenantId,
                         @Param("orderNo") String orderNo,
                         @Param("confirmedAt") LocalDateTime confirmedAt);

    @Update("""
            UPDATE promotion_usage
            SET status = 3, released_at = #{releasedAt}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND order_no = #{orderNo} AND status = 1
            """)
    int releaseByOrderNo(@Param("tenantId") long tenantId,
                         @Param("orderNo") String orderNo,
                         @Param("releasedAt") LocalDateTime releasedAt);

    @Update("""
            UPDATE promotion_usage
            SET status = 3, released_at = #{releasedAt}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND order_group_no = #{orderGroupNo} AND status = 1
            """)
    int releaseByOrderGroup(@Param("tenantId") long tenantId,
                            @Param("orderGroupNo") String orderGroupNo,
                            @Param("releasedAt") LocalDateTime releasedAt);
}
