package com.kemall.marketing.coupon.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.result.PageResult;
import com.kemall.marketing.coupon.domain.model.ExpiredCouponRef;
import com.kemall.marketing.coupon.domain.model.ExpiredLockRef;
import com.kemall.marketing.coupon.domain.model.ReceiveType;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.model.UserCouponStatus;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.UserCouponPO;
import com.kemall.marketing.coupon.infrastructure.persistence.mapper.UserCouponMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 用户优惠券仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class UserCouponRepositoryImpl implements UserCouponRepository {

    private final UserCouponMapper mapper;

    @Override
    public void save(UserCoupon coupon) {
        UserCouponPO po = toPO(coupon);
        po.setId(coupon.getId() == null ? IdWorker.getId() : coupon.getId());
        mapper.insert(po);
        coupon.setId(po.getId());
    }

    @Override
    public Optional<UserCoupon> findByIdForUpdate(long tenantId, long couponId) {
        return Optional.ofNullable(toDomain(mapper.findByIdForUpdate(tenantId, couponId)));
    }

    @Override
    public Optional<UserCoupon> findByCouponCode(long tenantId, long userId, String couponCode) {
        return Optional.ofNullable(toDomain(mapper.findByCouponCode(tenantId, userId, couponCode)));
    }

    @Override
    public Optional<UserCoupon> findByCouponCodeForUpdate(long tenantId, Long shopId, String couponCode) {
        return Optional.ofNullable(toDomain(mapper.findByCouponCodeForUpdate(tenantId, shopId, couponCode)));
    }

    @Override
    public Optional<UserCoupon> findByReceiveRequestId(long tenantId, String receiveRequestId) {
        return Optional.ofNullable(toDomain(mapper.findByReceiveRequestId(tenantId, receiveRequestId)));
    }

    @Override
    public int countByUserAndTemplate(long tenantId, long userId, long templateId) {
        return mapper.countByUserAndTemplate(tenantId, userId, templateId);
    }

    @Override
    public Map<Long, Integer> countByUserAndTemplates(long tenantId, long userId, Collection<Long> templateIds) {
        if (templateIds == null || templateIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> result = new HashMap<>();
        mapper.countGroupByTemplates(tenantId, userId, templateIds)
                .forEach(row -> result.put(row.getTemplateId(), row.getTotal() == null ? 0 : row.getTotal()));
        return result;
    }

    @Override
    public PageResult<UserCoupon> pageByUser(long tenantId, long userId, UserCouponStatus status,
                                             int page, int size) {
        LambdaQueryWrapper<UserCouponPO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserCouponPO::getTenantId, tenantId)
                .eq(UserCouponPO::getUserId, userId);
        if (status != null) {
            wrapper.eq(UserCouponPO::getStatus, status.code());
        }
        wrapper.orderByDesc(UserCouponPO::getReceivedAt)
                .orderByDesc(UserCouponPO::getId);

        Long total = mapper.selectCount(wrapper);
        int safeSize = Math.max(size, 1);
        int offset = Math.max((page - 1) * safeSize, 0);
        wrapper.last("LIMIT " + offset + ", " + safeSize);

        List<UserCoupon> records = mapper.selectList(wrapper).stream().map(this::toDomain).toList();
        return PageResult.of(records, total == null ? 0L : total, page, safeSize);
    }

    @Override
    public List<ExpiredCouponRef> scanExpiredCandidates(long cursorId, LocalDateTime now, int limit) {
        return mapper.scanExpiredCandidates(cursorId, now, limit).stream()
                .map(po -> new ExpiredCouponRef(po.getTenantId(), po.getCouponId()))
                .toList();
    }

    @Override
    public List<ExpiredLockRef> scanExpiredLockCandidates(long cursorId, LocalDateTime now, int limit) {
        return mapper.scanExpiredLockCandidates(cursorId, now, limit).stream()
                .map(po -> new ExpiredLockRef(po.getTenantId(), po.getCouponId(), po.getLockedOrderNo()))
                .toList();
    }

    @Override
    public int expire(long tenantId, long couponId) {
        return mapper.expire(tenantId, couponId);
    }

    @Override
    public int revoke(long tenantId, long couponId, LocalDateTime revokedAt, String revokeReason) {
        return mapper.revoke(tenantId, couponId, revokedAt, revokeReason);
    }

    @Override
    public int lock(long tenantId, long couponId, String orderNo, LocalDateTime lockedAt,
                    LocalDateTime lockExpiredAt) {
        return mapper.lock(tenantId, couponId, orderNo, lockedAt, lockExpiredAt);
    }

    @Override
    public int unlock(long tenantId, long couponId) {
        return mapper.unlock(tenantId, couponId);
    }

    @Override
    public int markUsed(long tenantId, long couponId, String orderNo, LocalDateTime usedAt) {
        return mapper.markUsed(tenantId, couponId, orderNo, usedAt);
    }

    @Override
    public java.util.List<UserCoupon> findLockedByOrderNo(long tenantId, String lockedOrderNo) {
        return mapper.findLockedByOrderNo(tenantId, lockedOrderNo).stream().map(this::toDomain).toList();
    }

    private UserCouponPO toPO(UserCoupon c) {
        UserCouponPO po = new UserCouponPO();
        po.setId(c.getId());
        po.setTenantId(c.getTenantId());
        po.setShopId(c.getShopId());
        po.setTemplateId(c.getTemplateId());
        po.setUserId(c.getUserId());
        po.setCouponCode(c.getCouponCode());
        po.setReceiveType(c.getReceiveType() == null ? null : c.getReceiveType().code());
        po.setSourceNo(c.getSourceNo());
        po.setReceiveRequestId(c.getReceiveRequestId());
        po.setStatus(c.getStatus() == null ? null : c.getStatus().code());
        po.setReceivedAt(c.getReceivedAt());
        po.setValidStartAt(c.getValidStartAt());
        po.setValidEndAt(c.getValidEndAt());
        po.setLockedOrderNo(c.getLockedOrderNo());
        po.setLockedAt(c.getLockedAt());
        po.setLockExpiredAt(c.getLockExpiredAt());
        po.setUsedOrderNo(c.getUsedOrderNo());
        po.setUsedAt(c.getUsedAt());
        po.setRevokedAt(c.getRevokedAt());
        po.setRevokeReason(c.getRevokeReason());
        return po;
    }

    private UserCoupon toDomain(UserCouponPO po) {
        if (po == null) {
            return null;
        }
        return UserCoupon.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .templateId(nz(po.getTemplateId()))
                .userId(nz(po.getUserId()))
                .couponCode(po.getCouponCode())
                .receiveType(ReceiveType.fromCode(po.getReceiveType()))
                .sourceNo(po.getSourceNo())
                .receiveRequestId(po.getReceiveRequestId())
                .status(UserCouponStatus.fromCode(po.getStatus()))
                .receivedAt(po.getReceivedAt())
                .validStartAt(po.getValidStartAt())
                .validEndAt(po.getValidEndAt())
                .lockedOrderNo(po.getLockedOrderNo())
                .lockedAt(po.getLockedAt())
                .lockExpiredAt(po.getLockExpiredAt())
                .usedOrderNo(po.getUsedOrderNo())
                .usedAt(po.getUsedAt())
                .revokedAt(po.getRevokedAt())
                .revokeReason(po.getRevokeReason())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
