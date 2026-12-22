package com.kemall.trade.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 退款单创建请求（售后侧发起，复用 Trade SKU 维度退款链路）。
 */
@Data
public class AftersaleRefundRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private String orderNo;

    /** 退款明细（SKU + 数量，同一次退款内 SKU 不允许重复） */
    private List<AfterSaleRefundLineRpc> lines;

    /** 退款原因（记录售后单号便于追溯） */
    private String reason;

    /**
     * 跳过 Trade 退款链路的库存补偿入库。
     *
     * <p>退货退款（type=2）置 true：实物经售后验收入库（aftersaleInbound），
     * 避免 Trade 补偿重复累加库存；仅退款（type=1）保持 false 由 Trade 补偿恢复库存。</p>
     */
    private Boolean skipInventoryCompensate;
}
