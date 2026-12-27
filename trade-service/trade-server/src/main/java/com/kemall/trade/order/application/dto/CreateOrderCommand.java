package com.kemall.trade.order.application.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 下单命令（应用层入参）。
 *
 * @param shopId 指定店铺（独立订单）；null 表示按购物车全量分组下单
 */
@Data
@Builder
public class CreateOrderCommand {

    private Long userId;

    private Long tenantId;

    /** 独立订单场景必填；订单组场景为 null */
    private Long shopId;

    /** 币种（ISO 4217）；空则由购物车分组推导并强制全组一致 */
    private String currency;

    /** 幂等键（Idempotency-Key 请求头） */
    private String idempotencyKey;

    /** 结算试算批次号（结算接口产出，下单只查询该结果，不做试算） */
    private String calculationNo;

    /** 是否强制创建订单组（/order-groups 端点） */
    private boolean forceGroup;

    /** 收货地址快照（必填） */
    private ReceiverInfo receiver;
}
