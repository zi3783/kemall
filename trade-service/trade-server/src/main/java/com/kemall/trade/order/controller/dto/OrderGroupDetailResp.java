package com.kemall.trace.order.controller.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 订单组详情响应（含组内子订单摘要）。
 */
@Data
@Builder
public class OrderGroupDetailResp {

    private OrderGroupResp group;

    private List<OrderSummaryResp> orders;
}
