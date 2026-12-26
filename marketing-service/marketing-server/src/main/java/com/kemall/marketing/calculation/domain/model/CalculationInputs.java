package com.kemall.marketing.calculation.domain.model;

import java.util.List;

/**
 * 营销计算入参值对象（订单组 → 子订单 → 明细行）。
 *
 * <p>商品与价格数据由 Trade / Cart 侧传入，营销服务不反查商品或价格服务。</p>
 */
public final class CalculationInputs {

    private CalculationInputs() {
    }

    /**
     * 订单组。
     */
    public record OrderGroup(String orderGroupNo, long userId, List<SubOrder> subOrders, List<String> couponCodes) {
    }

    /**
     * 子订单（对应 Trade 子订单）。
     */
    public record SubOrder(String orderNo, long shopId, List<Item> items) {
    }

    /**
     * 明细行。lineAmount 由调用方传入，作为营销计算的原始金额。
     */
    public record Item(long lineNo, long skuId, long categoryId, long brandId, int quantity,
                       long unitPrice, long lineAmount) {

        public long totalAmount() {
            return quantity * unitPrice;
        }
    }
}
