package com.kemall.marketing.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 营销试算 RPC 请求。
 */
@Data
public class CalculationRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 订单组号 */
    private String orderGroupNo;

    /** 本次试算使用的用户优惠券编码（可选，本阶段最多 1 张） */
    private String couponCode;

    private List<SubOrder> subOrders;

    @Data
    public static class SubOrder implements Serializable {

        private static final long serialVersionUID = 1L;

        private String orderNo;

        private long shopId;

        private List<Item> items;
    }

    @Data
    public static class Item implements Serializable {

        private static final long serialVersionUID = 1L;

        private long lineNo;

        private long skuId;

        private long categoryId;

        private long brandId;

        private int quantity;

        private long unitPrice;

        /** 行金额（分），由调用方计算 */
        private long lineAmount;
    }
}
