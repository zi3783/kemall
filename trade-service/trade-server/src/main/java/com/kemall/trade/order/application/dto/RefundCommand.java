package com.kemall.trade.order.application.dto;

import com.kemall.trade.order.domain.model.CancelTriggerSource;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 退款命令（SKU 维度部分退款）。
 */
@Data
@Builder
public class RefundCommand {

    private Long tenantId;

    private String orderNo;

    /** 退款明细（同一次退款内 SKU 不允许重复） */
    private List<RefundLine> lines;

    private String reason;

    private Long operatorId;

    private CancelTriggerSource source;

    /** 幂等键（必填） */
    private String idempotencyKey;
}
