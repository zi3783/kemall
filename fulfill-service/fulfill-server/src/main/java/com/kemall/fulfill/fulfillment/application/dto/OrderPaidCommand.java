package com.kemall.fulfill.fulfillment.application.dto;

import java.util.List;

/**
 * 订单已支付事件（trade-order-paid）解析后的建单命令。
 *
 * <p>载荷由交易服务在同一本地事务内随入账写入 Outbox，包含订单商品与收货地址快照；
 * 履约侧据此建单，不再反查交易/用户服务。</p>
 */
public record OrderPaidCommand(long tenantId,
                               long shopId,
                               long orderId,
                               String orderNo,
                               long userId,
                               String currency,
                               long paidAmount,
                               Long paidAtMillis,
                               List<Item> items,
                               Receiver receiver) {

    /**
     * 订单商品行（仅保留履约侧快照列所需的字段）。
     */
    public record Item(long orderItemId,
                       long skuId,
                       String spuName,
                       String skuName,
                       String skuSpecJson,
                       long quantity) {
    }

    /**
     * 收货地址快照。
     */
    public record Receiver(String receiverName,
                           String receiverPhone,
                           String country,
                           String state,
                           String city,
                           String district,
                           String address,
                           String postalCode) {
    }
}
