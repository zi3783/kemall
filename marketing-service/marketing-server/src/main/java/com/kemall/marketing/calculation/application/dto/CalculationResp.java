package com.kemall.marketing.calculation.application.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 营销试算结果响应。
 */
@Data
public class CalculationResp {

    private String calculationNo;

    private String orderGroupNo;

    /** 0试算 1已锁定 2已确认 3已失效 */
    private Integer status;

    private long originalAmount;

    private long promotionDiscount;

    private long couponDiscount;

    private long totalDiscount;

    private long payableAmount;

    private LocalDateTime expiredAt;

    /** 完整快照 JSON（仅详情接口返回，试算响应为 null） */
    private String snapshot;

    private List<SubOrderResp> subOrders;

    @Data
    public static class SubOrderResp {

        private String orderNo;

        private long shopId;

        private long originalAmount;

        private long activityDiscount;

        private long couponDiscount;

        private List<LineResp> lines;

        private List<UsageResp> usages;
    }

    @Data
    public static class LineResp {

        private long lineNo;

        private long skuId;

        private long originalAmount;

        private long activityDiscount;

        private long couponDiscount;
    }

    @Data
    public static class UsageResp {

        /** 1营销活动 2优惠券 */
        private Integer promotionType;

        private long promotionId;

        private Integer ruleVersion;

        private String usageGroupNo;

        private long discountAmount;
    }
}
