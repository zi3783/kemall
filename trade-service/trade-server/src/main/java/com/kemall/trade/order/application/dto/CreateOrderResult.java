package com.kemall.trace.order.application.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 下单结果。
 */
@Data
@Builder
public class CreateOrderResult {

    /** 订单组号；独立订单为 null */
    private String groupNo;

    /** 子订单号清单（shopId 升序） */
    private List<String> orderNos;

    private String currency;

    /** 合计应付（分） */
    private long payableAmount;

    /** 支付截止时间（超时自动取消） */
    private LocalDateTime paymentDeadline;
}
