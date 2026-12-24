package com.kemall.marketing.coupon.domain.service;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.CouponValidType;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 优惠券领取领域服务：领取资格判定与有效期计算（纯逻辑，不依赖持久化）。
 */
@Component
public class CouponReceiveDomainService {

    /** 计算得到的可用期。 */
    public record Validity(LocalDateTime validStartAt, LocalDateTime validEndAt) {
    }

    /**
     * 校验模板当前是否可领取，不满足时抛出精确错误码。
     *
     * <p>校验顺序：存在性 → 状态 → 领取窗口 → 库存。</p>
     */
    public void assertReceivable(CouponTemplate template, LocalDateTime now) {
        if (template == null) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND);
        }
        if (!template.isActive()) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_STATUS_INVALID,
                    Map.of("templateNo", template.getTemplateNo(),
                            "currentStatus", template.getStatus().name()));
        }
        if (now.isBefore(template.getReceiveStartAt()) || !now.isBefore(template.getReceiveEndAt())) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_IN_RECEIVE_TIME,
                    Map.of("templateNo", template.getTemplateNo(),
                            "receiveStartAt", template.getReceiveStartAt(),
                            "receiveEndAt", template.getReceiveEndAt(),
                            "now", now));
        }
        if (template.getIssuedCount() >= template.getTotalCount()) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_OUT_OF_STOCK,
                    Map.of("templateNo", template.getTemplateNo(),
                            "totalCount", template.getTotalCount(),
                            "issuedCount", template.getIssuedCount()));
        }
    }

    /**
     * 计算领取后的可用期。
     *
     * <p>固定有效期直接取模板配置；领取后 N 天以领取时刻为零点顺延（结束时间取当日 23:59:59.999）。</p>
     */
    public Validity resolveValidity(CouponTemplate template, LocalDateTime receivedAt) {
        if (template.getValidType() == CouponValidType.FIXED_PERIOD) {
            return new Validity(template.getValidStartAt(), template.getValidEndAt());
        }
        Integer days = template.getValidDays();
        if (days == null || days <= 0) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_TIME_INVALID,
                    Map.of("templateNo", template.getTemplateNo(), "validDays", String.valueOf(days)));
        }
        LocalDateTime start = receivedAt;
        LocalDateTime end = receivedAt.toLocalDate().plusDays(days).atTime(23, 59, 59, 999_000_000);
        if (!end.isAfter(start)) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_TIME_INVALID,
                    Map.of("templateNo", template.getTemplateNo(), "validDays", String.valueOf(days)));
        }
        return new Validity(start, end);
    }
}
