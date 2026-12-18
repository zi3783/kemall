package com.kemall.trace.order.application.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 取消结果。
 */
@Data
@Builder
public class CancelResult {

    /** 子订单号（组取消时为 null） */
    private String orderNo;

    /** 订单组号（单订单取消时为 null） */
    private String groupNo;

    /** 最终子订单状态码（60 已取消 / 70 已关闭） */
    private Integer status;

    /** 最终订单组状态码（70 已取消 / 80 部分取消） */
    private Integer groupStatus;

    /** 是否部分成功（仅组取消） */
    private boolean partial;

    /** 成功取消的子订单数（仅组取消） */
    private int cancelledCount;
}
