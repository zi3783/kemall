package com.kemall.marketing.calculation.domain.repository;

import com.kemall.marketing.calculation.domain.model.PromotionCalculation;

import java.util.Optional;

/**
 * 营销计算快照仓储接口。
 */
public interface PromotionCalculationRepository {

    void save(PromotionCalculation calculation);

    Optional<PromotionCalculation> findByCalculationNo(long tenantId, String calculationNo);
}
