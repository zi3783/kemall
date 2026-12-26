package com.kemall.marketing.calculation.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.calculation.domain.model.CalculationStatus;
import com.kemall.marketing.calculation.domain.model.PromotionCalculation;
import com.kemall.marketing.calculation.domain.repository.PromotionCalculationRepository;
import com.kemall.marketing.calculation.infrastructure.persistence.entity.PromotionCalculationPO;
import com.kemall.marketing.calculation.infrastructure.persistence.mapper.PromotionCalculationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 营销计算快照仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class PromotionCalculationRepositoryImpl implements PromotionCalculationRepository {

    private final PromotionCalculationMapper mapper;

    @Override
    public void save(PromotionCalculation calculation) {
        PromotionCalculationPO po = new PromotionCalculationPO();
        po.setId(calculation.getId() == null ? IdWorker.getId() : calculation.getId());
        po.setTenantId(calculation.getTenantId());
        po.setOrderGroupNo(calculation.getOrderGroupNo());
        po.setCalculationNo(calculation.getCalculationNo());
        po.setCalculationStatus(calculation.getStatus() == null ? null : calculation.getStatus().code());
        po.setOriginalAmount(calculation.getOriginalAmount());
        po.setPromotionDiscount(calculation.getPromotionDiscount());
        po.setCouponDiscount(calculation.getCouponDiscount());
        po.setTotalDiscount(calculation.getTotalDiscount());
        po.setPayableAmount(calculation.getPayableAmount());
        po.setCalculationSnapshot(calculation.getCalculationSnapshot());
        po.setExpiredAt(calculation.getExpiredAt());
        po.setConfirmedAt(calculation.getConfirmedAt());
        mapper.insert(po);
        calculation.setId(po.getId());
        calculation.setCreatedAt(po.getCreatedAt());
        calculation.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public Optional<PromotionCalculation> findByCalculationNo(long tenantId, String calculationNo) {
        return Optional.ofNullable(toDomain(mapper.findByCalculationNo(tenantId, calculationNo)));
    }

    @Override
    public Optional<PromotionCalculation> findByCalculationNoForUpdate(long tenantId, String calculationNo) {
        return Optional.ofNullable(toDomain(mapper.findByCalculationNoForUpdate(tenantId, calculationNo)));
    }

    @Override
    public int updateStatus(long tenantId, String calculationNo, CalculationStatus expected,
                            CalculationStatus target, java.time.LocalDateTime confirmedAt) {
        return mapper.updateStatus(tenantId, calculationNo, expected.code(), target.code(), confirmedAt);
    }

    @Override
    public int releaseByOrderGroup(long tenantId, String orderGroupNo) {
        return mapper.releaseByOrderGroup(tenantId, orderGroupNo);
    }

    @Override
    public int confirmByOrderGroup(long tenantId, String orderGroupNo, java.time.LocalDateTime confirmedAt) {
        return mapper.confirmByOrderGroup(tenantId, orderGroupNo, confirmedAt);
    }

    private PromotionCalculation toDomain(PromotionCalculationPO po) {
        if (po == null) {
            return null;
        }
        return PromotionCalculation.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .orderGroupNo(po.getOrderGroupNo())
                .calculationNo(po.getCalculationNo())
                .status(CalculationStatus.fromCode(po.getCalculationStatus()))
                .originalAmount(nz(po.getOriginalAmount()))
                .promotionDiscount(nz(po.getPromotionDiscount()))
                .couponDiscount(nz(po.getCouponDiscount()))
                .totalDiscount(nz(po.getTotalDiscount()))
                .payableAmount(nz(po.getPayableAmount()))
                .calculationSnapshot(po.getCalculationSnapshot())
                .expiredAt(po.getExpiredAt())
                .confirmedAt(po.getConfirmedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
