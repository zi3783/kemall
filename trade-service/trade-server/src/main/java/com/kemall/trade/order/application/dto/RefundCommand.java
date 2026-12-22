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

    /**
     * 跳过退款成功后的库存补偿入库。
     *
     * <p>售后退货退款（实物经退货验收回流，由售后服务按验收通过数量入库）置 true，
     * 避免 Trade 补偿与售后验收入库双重累加库存；仅退款等货未发出的场景保持 false（默认）。</p>
     */
    private Boolean skipInventoryCompensate;
}
