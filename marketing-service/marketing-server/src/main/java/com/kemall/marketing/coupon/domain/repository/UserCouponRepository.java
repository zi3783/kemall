package com.kemall.marketing.coupon.domain.repository;

import com.kemall.common.contract.result.PageResult;
import com.kemall.marketing.coupon.domain.model.ExpiredCouponRef;
import com.kemall.marketing.coupon.domain.model.ExpiredLockRef;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.model.UserCouponStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 用户优惠券仓储接口。
 */
public interface UserCouponRepository {

    void save(UserCoupon coupon);

    /** 行锁读取，用于撤销/过期等状态迁移。 */
    Optional<UserCoupon> findByIdForUpdate(long tenantId, long couponId);

    /** 按用户 + 券编码查询（校验归属）。 */
    Optional<UserCoupon> findByCouponCode(long tenantId, long userId, String couponCode);

    /**
     * 管理端按券编码加锁读取；shopId 为 null 表示租户级可跨店铺操作。
     */
    Optional<UserCoupon> findByCouponCodeForUpdate(long tenantId, Long shopId, String couponCode);

    /** 按领取幂等键查询（唯一键 uk_coupon_receive_request）。 */
    Optional<UserCoupon> findByReceiveRequestId(long tenantId, String receiveRequestId);

    /** 统计用户对某模板已领取数量（含所有状态，防重复领取）。 */
    int countByUserAndTemplate(long tenantId, long userId, long templateId);

    /** 批量统计用户对多个模板已领取数量，返回 templateId → count。 */
    Map<Long, Integer> countByUserAndTemplates(long tenantId, long userId, Collection<Long> templateIds);

    /** 分页查询用户的优惠券。 */
    PageResult<UserCoupon> pageByUser(long tenantId, long userId, UserCouponStatus status, int page, int size);

    /** 游标扫描已过期候选（status IN (0,1) AND valid_end_at <= now），跨租户。 */
    List<ExpiredCouponRef> scanExpiredCandidates(long cursorId, LocalDateTime now, int limit);

    /**
     * 游标扫描锁定过期候选（status=1 AND lock_expired_at <= now），跨租户。
     *
     * <p>用于兜底「TCC Confirm 成功但订单长时间未支付且取消事件丢失」导致的孤儿锁。</p>
     */
    List<ExpiredLockRef> scanExpiredLockCandidates(long cursorId, LocalDateTime now, int limit);

    /** 状态迁移为已过期并清空锁定字段，仅对 status IN (0,1) 生效。 */
    int expire(long tenantId, long couponId);

    /** 状态迁移为已撤销并清空锁定字段，仅对 status IN (0,1) 生效。 */
    int revoke(long tenantId, long couponId, LocalDateTime revokedAt, String revokeReason);

    /** 锁定（0→1），仅对 status=0 生效。 */
    int lock(long tenantId, long couponId, String orderNo, LocalDateTime lockedAt, LocalDateTime lockExpiredAt);

    /** 释放锁定（1→0），仅对 status=1 生效。 */
    int unlock(long tenantId, long couponId);

    /** 核销（1→2），仅对 status=1 生效。 */
    int markUsed(long tenantId, long couponId, String orderNo, LocalDateTime usedAt);

    /** 按锁定单号查询已锁定券（按主键升序）。 */
    java.util.List<UserCoupon> findLockedByOrderNo(long tenantId, String lockedOrderNo);
}
