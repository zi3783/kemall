package com.kemall.trade.order.domain.model;

import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 退款业务单聚合根（refund_order）。
 *
 * <p>与 Pay 侧 refund 一一对应：{@code id / refund_no} 作为跨服务业务身份回填到
 * {@code RefundRpcRequest.tradeRefundOrderId / tradeRefundNo}；{@code pay_refund_no}
 * 在退款成功后回写，仅作跨服务引用。</p>
 */
public class RefundOrder {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private Long orderPaymentRecordId;

    private String refundNo;

    private String payRefundNo;

    private Long userId;

    private RefundType refundType;

    private Long refundAmount;

    private String currency;

    private RefundOrderStatus status;

    private Integer reasonType;

    private String reason;

    /** 是否跳过库存补偿入库（售后退货退款已由验收环节入库；异步退款由结果消费侧读取） */
    private boolean skipInventoryCompensate;

    /** 受理该退款的订单操作幂等键（异步结果消费时定位 order_operation） */
    private String operationKey;

    private String requestHash;

    private String idempotencyKey;

    private LocalDateTime appliedAt;

    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private List<RefundOrderItem> items = new ArrayList<>();

    /**
     * 新建退款单：本期跳过审核，直接进入 2 退款处理中。
     */
    public static RefundOrder start(Long id, Long tenantId, Long shopId, Long orderId,
                                    Long orderPaymentRecordId, String refundNo, Long userId,
                                    RefundType refundType, long refundAmount, String currency,
                                    Integer reasonType, String reason, boolean skipInventoryCompensate,
                                    String operationKey, String requestHash, String idempotencyKey,
                                    LocalDateTime appliedAt) {
        if (refundAmount <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_AMOUNT_EXCEEDED,
                    Map.of("refundAmount", refundAmount));
        }
        RefundOrder refundOrder = new RefundOrder();
        refundOrder.id = id;
        refundOrder.tenantId = tenantId;
        refundOrder.shopId = shopId;
        refundOrder.orderId = orderId;
        refundOrder.orderPaymentRecordId = orderPaymentRecordId;
        refundOrder.refundNo = refundNo;
        refundOrder.userId = userId;
        refundOrder.refundType = refundType;
        refundOrder.refundAmount = refundAmount;
        refundOrder.currency = currency;
        refundOrder.status = RefundOrderStatus.PROCESSING;
        refundOrder.reasonType = reasonType;
        refundOrder.reason = reason;
        refundOrder.skipInventoryCompensate = skipInventoryCompensate;
        refundOrder.operationKey = operationKey;
        refundOrder.requestHash = requestHash;
        refundOrder.idempotencyKey = idempotencyKey;
        refundOrder.appliedAt = appliedAt;
        return refundOrder;
    }

    /**
     * 持久化重建（明细由仓储另行装配）。
     */
    public static RefundOrder restore(Long id, Long tenantId, Long shopId, Long orderId,
                                      Long orderPaymentRecordId, String refundNo, String payRefundNo,
                                      Long userId, Integer refundType, Long refundAmount, String currency,
                                      Integer status, Integer reasonType, String reason,
                                      boolean skipInventoryCompensate, String operationKey,
                                      String requestHash, String idempotencyKey,
                                      LocalDateTime appliedAt, LocalDateTime completedAt) {
        RefundOrder refundOrder = new RefundOrder();
        refundOrder.id = id;
        refundOrder.tenantId = tenantId;
        refundOrder.shopId = shopId;
        refundOrder.orderId = orderId;
        refundOrder.orderPaymentRecordId = orderPaymentRecordId;
        refundOrder.refundNo = refundNo;
        refundOrder.payRefundNo = payRefundNo;
        refundOrder.userId = userId;
        refundOrder.refundType = RefundType.fromCode(refundType);
        refundOrder.refundAmount = refundAmount;
        refundOrder.currency = currency;
        refundOrder.status = RefundOrderStatus.fromCode(status);
        refundOrder.reasonType = reasonType;
        refundOrder.reason = reason;
        refundOrder.skipInventoryCompensate = skipInventoryCompensate;
        refundOrder.operationKey = operationKey;
        refundOrder.requestHash = requestHash;
        refundOrder.idempotencyKey = idempotencyKey;
        refundOrder.appliedAt = appliedAt;
        refundOrder.completedAt = completedAt;
        return refundOrder;
    }

    /**
     * 追加明细并回填 refund_order_id。
     */
    public void addItem(RefundOrderItem item) {
        item.bindRefundOrderId(this.id);
        this.items.add(item);
    }

    /**
     * 退款成功：2 处理中 → 3 退款成功，回写 Pay 退款单号。
     */
    public void markSuccess(String payRefundNo, LocalDateTime completedAt) {
        if (status == RefundOrderStatus.SUCCESS) {
            return;
        }
        if (status != RefundOrderStatus.PROCESSING && status != RefundOrderStatus.APPLIED) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_STATUS_INVALID,
                    Map.of("refundNo", String.valueOf(refundNo), "status", status.code(),
                            "target", RefundOrderStatus.SUCCESS.code()));
        }
        this.payRefundNo = payRefundNo;
        this.status = RefundOrderStatus.SUCCESS;
        this.completedAt = completedAt;
    }

    /**
     * 退款失败：非终态 → 4 退款失败。
     */
    public void markFailed(String failureReason, LocalDateTime completedAt) {
        if (status.isFinal()) {
            return;
        }
        this.status = RefundOrderStatus.FAILED;
        this.reason = failureReason;
        this.completedAt = completedAt;
    }

    public boolean isSuccess() {
        return status.isSuccess();
    }

    public boolean isTerminalFailed() {
        return status == RefundOrderStatus.FAILED || status == RefundOrderStatus.CLOSED;
    }

    public Long getId() {
        return id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public Long getShopId() {
        return shopId;
    }

    public Long getOrderId() {
        return orderId;
    }

    public Long getOrderPaymentRecordId() {
        return orderPaymentRecordId;
    }

    public String getRefundNo() {
        return refundNo;
    }

    public String getPayRefundNo() {
        return payRefundNo;
    }

    public Long getUserId() {
        return userId;
    }

    public RefundType getRefundType() {
        return refundType;
    }

    public Long getRefundAmount() {
        return refundAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public RefundOrderStatus getStatus() {
        return status;
    }

    public Integer getReasonType() {
        return reasonType;
    }

    public String getReason() {
        return reason;
    }

    /**
     * 是否跳过库存补偿入库（售后退货退款由验收环节入库，退款结果消费侧据此跳过补偿）。
     */
    public boolean isSkipInventoryCompensate() {
        return skipInventoryCompensate;
    }

    /**
     * 受理该退款的订单操作幂等键（异步结果消费时定位 order_operation，缺失时回退退款单幂等键）。
     */
    public String getOperationKey() {
        return operationKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public LocalDateTime getAppliedAt() {
        return appliedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public List<RefundOrderItem> getItems() {
        return items;
    }

    public void setItems(List<RefundOrderItem> items) {
        this.items = items == null ? new ArrayList<>() : items;
    }
}
