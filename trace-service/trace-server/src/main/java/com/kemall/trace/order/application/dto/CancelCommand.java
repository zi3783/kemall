package com.kemall.trace.order.application.dto;

import com.kemall.trace.order.domain.model.CancelTriggerSource;
import lombok.Builder;
import lombok.Data;

/**
 * 统一取消命令（用户 / 店铺 / 平台 / 系统超时共用）。
 */
@Data
@Builder
public class CancelCommand {

    private CancelScope scope;

    /** 租户 ID（消费者/店铺来自登录上下文；系统超时来自事件载荷） */
    private Long tenantId;

    /** 子订单号（scope=ORDER）或订单组号（scope=GROUP） */
    private String targetNo;

    /** 取消来源 */
    private CancelTriggerSource source;

    /** 店铺作用域（店铺端取消时必填，用于归属校验；消费者端为 null） */
    private Long shopId;

    /** 操作人 ID（系统为 null） */
    private Long operatorId;

    /** 取消原因类型（1超时关闭 2用户取消 3商家取消 4平台取消） */
    private Integer reasonType;

    private String reason;

    /** 幂等键（必填） */
    private String idempotencyKey;
}
