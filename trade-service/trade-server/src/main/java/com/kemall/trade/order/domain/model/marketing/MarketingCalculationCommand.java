package com.kemall.trade.order.domain.model.marketing;

import java.util.List;

/**
 * 营销试算入参（domain 层模型，由 infra 网关映射为 RPC 契约）。
 *
 * <p>结算阶段一次性把一个订单组（或独立订单）的全部子订单、明细行提交给营销服务；
 * {@code orderGroupNo} 对独立订单取该订单号，保证 {@code promotion_calculation.order_group_no}
 * 非空约束与后续 TCC Try 的组号一致。</p>
 */
public record MarketingCalculationCommand(String orderGroupNo, String couponCode, List<SubOrder> subOrders) {

    /**
     * 子订单：订单号由交易侧在结算时预生成，营销 Confirm 阶段用它落 promotion_usage。
     */
    public record SubOrder(String orderNo, long shopId, List<Item> items) {
    }

    /**
     * 明细行：{@code lineNo} 固定为 SKU ID（同一店铺分组内 SKU 唯一），结算与下单可稳定对齐。
     */
    public record Item(long lineNo, long skuId, long categoryId, long brandId,
                       int quantity, long unitPrice, long lineAmount) {
    }
}
