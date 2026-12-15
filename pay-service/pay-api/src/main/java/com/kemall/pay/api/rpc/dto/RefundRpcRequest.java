package com.kemall.pay.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 退款请求。
 *
 * <p>金额口径：交易服务按 SKU 维度计算本次退款金额（分），
 * 且必须不超过「实付 - 已退」；退款成功后由交易服务发起独立的库存补偿入库，
 * 禁止释放已扣减的库存预占。</p>
 */
@Data
public class RefundRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    /** 子订单 ID（trade_order.id） */
    private Long orderId;

    /** 子订单号（trade_order.order_no） */
    private String orderNo;

    /** Pay 服务支付单号 */
    private String paymentNo;

    /** 本次退款金额（分） */
    private Long refundAmount;

    /** 币种 ISO 4217 */
    private String currency;

    /** 退款原因 */
    private String reason;
}
