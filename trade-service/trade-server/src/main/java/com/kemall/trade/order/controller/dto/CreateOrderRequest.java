package com.kemall.trade.order.controller.dto;

import com.kemall.trade.order.application.dto.ReceiverInfo;
import lombok.Data;

/**
 * 下单请求。
 */
@Data
public class CreateOrderRequest {

    private Long shopId;

    private String currency;

    /** 结算试算批次号（必填，由结算接口 /orders/settlement 产出） */
    private String calculationNo;

    /** 收货地址快照（必填；下单时固化，发货不再读取用户默认地址） */
    private ReceiverInfo receiver;
}
