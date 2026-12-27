package com.kemall.trade.order.application.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 结算试算命令（应用层入参）。
 */
@Data
@Builder
public class SettlementCommand {

    private Long userId;

    /** 指定店铺（独立订单场景）；null 表示按购物车全量分组 */
    private Long shopId;

    /** 币种（ISO 4217）；空则由购物车分组推导并强制全组一致 */
    private String currency;

    /** 选用的用户优惠券编码（可选，本阶段最多 1 张） */
    private String couponCode;

    /** 是否强制按订单组结算 */
    private boolean forceGroup;
}
