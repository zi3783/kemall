package com.kemall.marketing.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 营销试算 RPC 响应。
 */
@Data
public class CalculationRpcResponse implements Serializable {

    private static final long serialVersionUID = 1L;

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

    private List<SubOrder> subOrders;

    @Data
    public static class SubOrder implements Serializable {

        private static final long serialVersionUID = 1L;

        private String orderNo;

        private long shopId;

        private long originalAmount;

        private long activityDiscount;

        private long couponDiscount;

        private List<Line> lines;

        private List<Usage> usages;
    }

    @Data
    public static class Line implements Serializable {

        private static final long serialVersionUID = 1L;

        private long lineNo;

        private long skuId;

        private long originalAmount;

        private long activityDiscount;

        private long couponDiscount;
    }

    @Data
    public static class Usage implements Serializable {

        private static final long serialVersionUID = 1L;

        private Integer promotionType;

        private long promotionId;

        private Integer ruleVersion;

        private String usageGroupNo;

        private long discountAmount;
    }
}
