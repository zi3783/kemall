package com.kemall.marketing.calculation.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.marketing.calculation.application.dto.CalculationResp;
import com.kemall.marketing.calculation.domain.model.CalculationSnapshot;
import com.kemall.marketing.calculation.domain.model.PromotionCalculation;
import com.kemall.marketing.calculation.domain.repository.PromotionCalculationRepository;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 营销计算查询服务。
 *
 * <p>按租户 + 快照归属用户校验，越权一律按「不存在」返回。</p>
 */
@Service
@RequiredArgsConstructor
public class CalculationQueryAppService {

    private final PromotionCalculationRepository calculationRepository;
    private final ObjectMapper objectMapper;

    public CalculationResp detail(long tenantId, long userId, String calculationNo) {
        PromotionCalculation calculation = calculationRepository.findByCalculationNo(tenantId, calculationNo)
                .orElseThrow(() -> notFound(calculationNo));
        CalculationSnapshot.Snapshot snapshot = readSnapshot(calculation);
        if (snapshot.input() == null || snapshot.input().userId() != userId) {
            throw notFound(calculationNo);
        }
        CalculationResp resp = CalculationAppService.toResp(calculation, snapshot);
        resp.setSnapshot(calculation.getCalculationSnapshot());
        return resp;
    }

    public CalculationSnapshot.Snapshot readSnapshot(PromotionCalculation calculation) {
        try {
            return objectMapper.readValue(calculation.getCalculationSnapshot(), CalculationSnapshot.Snapshot.class);
        } catch (JsonProcessingException e) {
            throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_SNAPSHOT_INVALID,
                    Map.of("calculationNo", calculation.getCalculationNo()), e);
        }
    }

    private MarketingBusinessException notFound(String calculationNo) {
        return new MarketingBusinessException(MarketingErrorCode.CALCULATION_NOT_FOUND,
                Map.of("calculationNo", calculationNo));
    }
}
