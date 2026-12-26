package com.kemall.marketing.calculation.domain.repository;

import com.kemall.marketing.calculation.domain.model.PromotionCalculation;

import java.util.Optional;

/**
 * 营销计算快照仓储接口。
 */
public interface PromotionCalculationRepository {

    void save(PromotionCalculation calculation);

    Optional<PromotionCalculation> findByCalculationNo(long tenantId, String calculationNo);

    /** 行锁读取（TCC 事务内使用）。 */
    Optional<PromotionCalculation> findByCalculationNoForUpdate(long tenantId, String calculationNo);

    /**
     * 条件状态迁移，返回影响行数（0 表示当前状态不符，可用于并发仲裁）。
     */
    int updateStatus(long tenantId, String calculationNo,
                     com.kemall.marketing.calculation.domain.model.CalculationStatus expected,
                     com.kemall.marketing.calculation.domain.model.CalculationStatus target,
                     java.time.LocalDateTime confirmedAt);

    /** 订单组维度失效（订单取消时把试算/已锁定快照置为已失效）。 */
    int releaseByOrderGroup(long tenantId, String orderGroupNo);

    /** 订单组维度确认使用（支付完成后核销）。 */
    int confirmByOrderGroup(long tenantId, String orderGroupNo, java.time.LocalDateTime confirmedAt);
}
