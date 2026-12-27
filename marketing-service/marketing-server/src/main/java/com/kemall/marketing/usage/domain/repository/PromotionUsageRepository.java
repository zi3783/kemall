package com.kemall.marketing.usage.domain.repository;

import com.kemall.marketing.usage.domain.model.PromotionUsage;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 营销权益使用记录仓储接口。
 */
public interface PromotionUsageRepository {

    /** 批量写入锁定记录（唯一键 uk_promotion_usage_order 兜底重复）。 */
    void saveBatch(List<PromotionUsage> usages);

    List<PromotionUsage> findByOrderNo(long tenantId, String orderNo);

    List<PromotionUsage> findByOrderGroupNo(long tenantId, String orderGroupNo);

    /** 订单组下未确认（status<>2）的记录数，用于判定是否全部核销完成。 */
    long countNotConfirmedByOrderGroup(long tenantId, String orderGroupNo);

    /** 订单组下仍处于锁定态（status=1）的记录数，用于判定是否全部释放。 */
    long countLockedByOrderGroup(long tenantId, String orderGroupNo);

    /** 券维度有效使用记录数（status IN (1,2)），用于精确释放时判定是否可解锁券。 */
    long countActiveByCoupon(long tenantId, long couponId);

    /** 相对 orderGroupNo 是否已存在锁定记录（Confirm 幂等判定）。 */
    boolean existsByOrderGroup(long tenantId, String orderGroupNo);

    /** 子订单维度锁定 → 确认使用。 */
    int confirmByOrderNo(long tenantId, String orderNo, LocalDateTime confirmedAt);

    /** 子订单维度锁定 → 释放。 */
    int releaseByOrderNo(long tenantId, String orderNo, LocalDateTime releasedAt);

    /** 订单组维度锁定 → 释放（整组取消）。 */
    int releaseByOrderGroup(long tenantId, String orderGroupNo, LocalDateTime releasedAt);
}
