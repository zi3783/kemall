package com.kemall.marketing.usage.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.usage.domain.model.PromotionType;
import com.kemall.marketing.usage.domain.model.PromotionUsage;
import com.kemall.marketing.usage.domain.model.PromotionUsageStatus;
import com.kemall.marketing.usage.domain.repository.PromotionUsageRepository;
import com.kemall.marketing.usage.infrastructure.persistence.entity.PromotionUsagePO;
import com.kemall.marketing.usage.infrastructure.persistence.mapper.PromotionUsageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 营销权益使用记录仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class PromotionUsageRepositoryImpl implements PromotionUsageRepository {

    private final PromotionUsageMapper mapper;

    @Override
    public void saveBatch(List<PromotionUsage> usages) {
        if (usages == null || usages.isEmpty()) {
            return;
        }
        List<PromotionUsagePO> pos = usages.stream().map(this::toPO).toList();
        mapper.batchInsert(pos);
    }

    @Override
    public List<PromotionUsage> findByOrderNo(long tenantId, String orderNo) {
        return mapper.findByOrderNo(tenantId, orderNo).stream().map(this::toDomain).toList();
    }

    @Override
    public List<PromotionUsage> findByOrderGroupNo(long tenantId, String orderGroupNo) {
        return mapper.findByOrderGroupNo(tenantId, orderGroupNo).stream().map(this::toDomain).toList();
    }

    @Override
    public long countNotConfirmedByOrderGroup(long tenantId, String orderGroupNo) {
        return mapper.countNotConfirmedByOrderGroup(tenantId, orderGroupNo);
    }

    @Override
    public long countLockedByOrderGroup(long tenantId, String orderGroupNo) {
        return mapper.countLockedByOrderGroup(tenantId, orderGroupNo);
    }

    @Override
    public long countActiveByCoupon(long tenantId, long couponId) {
        return mapper.countActiveByCoupon(tenantId, couponId);
    }

    @Override
    public boolean existsByOrderGroup(long tenantId, String orderGroupNo) {
        return mapper.countLockedByOrderGroup(tenantId, orderGroupNo) > 0;
    }

    @Override
    public int confirmByOrderNo(long tenantId, String orderNo, LocalDateTime confirmedAt) {
        return mapper.confirmByOrderNo(tenantId, orderNo, confirmedAt);
    }

    @Override
    public int releaseByOrderNo(long tenantId, String orderNo, LocalDateTime releasedAt) {
        return mapper.releaseByOrderNo(tenantId, orderNo, releasedAt);
    }

    @Override
    public int releaseByOrderGroup(long tenantId, String orderGroupNo, LocalDateTime releasedAt) {
        return mapper.releaseByOrderGroup(tenantId, orderGroupNo, releasedAt);
    }

    private PromotionUsagePO toPO(PromotionUsage usage) {
        PromotionUsagePO po = new PromotionUsagePO();
        po.setId(usage.getId() == null ? IdWorker.getId() : usage.getId());
        po.setTenantId(usage.getTenantId());
        po.setShopId(usage.getShopId());
        po.setUsageGroupNo(usage.getUsageGroupNo());
        po.setOrderNo(usage.getOrderNo());
        po.setOrderGroupNo(usage.getOrderGroupNo());
        po.setPromotionType(usage.getPromotionType() == null ? null : usage.getPromotionType().code());
        po.setPromotionId(usage.getPromotionId());
        po.setRuleVersion(usage.getRuleVersion());
        po.setDiscountAmount(usage.getDiscountAmount());
        po.setStatus(usage.getStatus() == null ? null : usage.getStatus().code());
        po.setLockedAt(usage.getLockedAt());
        po.setConfirmedAt(usage.getConfirmedAt());
        po.setReleasedAt(usage.getReleasedAt());
        return po;
    }

    private PromotionUsage toDomain(PromotionUsagePO po) {
        if (po == null) {
            return null;
        }
        return PromotionUsage.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .usageGroupNo(po.getUsageGroupNo())
                .orderNo(po.getOrderNo())
                .orderGroupNo(po.getOrderGroupNo())
                .promotionType(PromotionType.fromCode(po.getPromotionType()))
                .promotionId(po.getPromotionId())
                .ruleVersion(po.getRuleVersion())
                .discountAmount(po.getDiscountAmount() == null ? 0L : po.getDiscountAmount())
                .status(PromotionUsageStatus.fromCode(po.getStatus()))
                .lockedAt(po.getLockedAt())
                .confirmedAt(po.getConfirmedAt())
                .releasedAt(po.getReleasedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
