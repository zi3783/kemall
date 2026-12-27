package com.kemall.trade.order.application.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 结算试算结果（前端结算页展示，并作为下单入参 calculationNo 的来源）。
 */
@Data
@Builder
public class SettlementResult {

    /** 营销试算批次号（下单必传） */
    private String calculationNo;

    /** 订单组号；独立订单为 null */
    private String orderGroupNo;

    private String currency;

    private long originalAmount;

    private long activityDiscount;

    private long couponDiscount;

    private long totalDiscount;

    private long payableAmount;

    /** 试算结果过期时间（过期需重新结算） */
    private LocalDateTime expiresAt;

    private List<Group> groups;

    /**
     * 店铺分组：orderNo 为结算时预生成的订单号，下单会原样复用。
     */
    @Data
    @Builder
    public static class Group {

        private long shopId;

        private String orderNo;

        private long originalAmount;

        private long activityDiscount;

        private long couponDiscount;

        private long payableAmount;

        private List<Line> lines;
    }

    /**
     * 明细行：lineNo 固定为 SKU ID。
     */
    @Data
    @Builder
    public static class Line {

        private long skuId;

        private int quantity;

        private long unitPrice;

        private long originalAmount;

        private long activityDiscount;

        private long couponDiscount;

        private long payableAmount;
    }
}
