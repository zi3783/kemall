package com.kemall.pay.payment.domain.model;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 退款执行尝试（pay_db.refund_attempt）。
 *
 * <p>状态字典复用 {@link AttemptStatus}（0待执行 1处理中 2成功 3明确失败 4结果未知），
 * {@code request_no} = refund_no + "-" + attempt_no，执行方按该值原子去重。</p>
 */
public class RefundAttempt {

    private Long id;

    private Long tenantId;

    private Long refundId;

    private String refundNo;

    private Integer attemptNo;

    private String providerType;

    private String providerAccountRef;

    private String requestNo;

    private String providerTransactionNo;

    private Long amount;

    private AttemptStatus status;

    private LocalDateTime requestAt;

    private LocalDateTime finishedAt;

    private String errorCode;

    private String errorMessage;

    private String requestSnapshot;

    private String responseSnapshot;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 创建待执行的退款尝试。
     */
    public static RefundAttempt pending(Long id, Long tenantId, Long refundId, String refundNo,
                                        int attemptNo, long amount, String providerType) {
        if (tenantId == null || tenantId <= 0 || refundId == null || refundId <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "refund attempt requires refund"));
        }
        if (attemptNo <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID, Map.of("attemptNo", attemptNo));
        }
        if (amount <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID, Map.of("amount", amount));
        }
        RefundAttempt attempt = new RefundAttempt();
        attempt.id = id;
        attempt.tenantId = tenantId;
        attempt.refundId = refundId;
        attempt.refundNo = refundNo;
        attempt.attemptNo = attemptNo;
        attempt.providerType = providerType;
        attempt.requestNo = requestNoOf(refundNo, attemptNo);
        attempt.amount = amount;
        attempt.status = AttemptStatus.PENDING;
        return attempt;
    }

    /**
     * 持久化重建。
     */
    public static RefundAttempt restore(Long id, Long tenantId, Long refundId, String refundNo,
                                        Integer attemptNo, String providerType, String providerAccountRef,
                                        String requestNo, String providerTransactionNo, Long amount,
                                        Integer status, LocalDateTime requestAt, LocalDateTime finishedAt,
                                        String errorCode, String errorMessage,
                                        String requestSnapshot, String responseSnapshot) {
        RefundAttempt attempt = new RefundAttempt();
        attempt.id = id;
        attempt.tenantId = tenantId;
        attempt.refundId = refundId;
        attempt.refundNo = refundNo;
        attempt.attemptNo = attemptNo;
        attempt.providerType = providerType;
        attempt.providerAccountRef = providerAccountRef;
        attempt.requestNo = requestNo;
        attempt.providerTransactionNo = providerTransactionNo;
        attempt.amount = amount;
        attempt.status = AttemptStatus.fromCode(status);
        attempt.requestAt = requestAt;
        attempt.finishedAt = finishedAt;
        attempt.errorCode = errorCode;
        attempt.errorMessage = errorMessage;
        attempt.requestSnapshot = requestSnapshot;
        attempt.responseSnapshot = responseSnapshot;
        return attempt;
    }

    /**
     * 退款执行幂等号：退款单号 + 执行序号。
     */
    public static String requestNoOf(String refundNo, int attemptNo) {
        return refundNo + "-" + attemptNo;
    }

    /**
     * 开始执行：PENDING → PROCESSING（调用方须先锁定本行）。
     */
    public void beginExecute(String requestSnapshot) {
        if (status != AttemptStatus.PENDING) {
            throw new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                    Map.of("attemptNo", attemptNo, "current", status.code(),
                            "target", AttemptStatus.PROCESSING.code()));
        }
        this.status = AttemptStatus.PROCESSING;
        this.requestAt = LocalDateTime.now();
        this.requestSnapshot = requestSnapshot;
    }

    /**
     * 标记成功：PROCESSING → SUCCESS。
     */
    public void markSuccess(String providerTransactionNo, String responseSnapshot) {
        if (status != AttemptStatus.PROCESSING) {
            throw new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                    Map.of("attemptNo", attemptNo, "current", status.code(),
                            "target", AttemptStatus.SUCCESS.code()));
        }
        this.status = AttemptStatus.SUCCESS;
        this.providerTransactionNo = providerTransactionNo;
        this.finishedAt = LocalDateTime.now();
        this.responseSnapshot = responseSnapshot;
    }

    /**
     * 标记明确失败：PROCESSING → FAILED。
     */
    public void markFailed(String errorCode, String errorMessage, String responseSnapshot) {
        if (status != AttemptStatus.PROCESSING) {
            throw new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                    Map.of("attemptNo", attemptNo, "current", status.code(),
                            "target", AttemptStatus.FAILED.code()));
        }
        this.status = AttemptStatus.FAILED;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.finishedAt = LocalDateTime.now();
        this.responseSnapshot = responseSnapshot;
    }

    /**
     * 标记结果未知：PROCESSING → UNKNOWN。
     */
    public void markUnknown(String responseSnapshot) {
        if (status != AttemptStatus.PROCESSING) {
            throw new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                    Map.of("attemptNo", attemptNo, "current", status.code(),
                            "target", AttemptStatus.UNKNOWN.code()));
        }
        this.status = AttemptStatus.UNKNOWN;
        this.finishedAt = LocalDateTime.now();
        this.responseSnapshot = responseSnapshot;
    }

    public Long getId() {
        return id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public Long getRefundId() {
        return refundId;
    }

    public String getRefundNo() {
        return refundNo;
    }

    public Integer getAttemptNo() {
        return attemptNo;
    }

    public String getProviderType() {
        return providerType;
    }

    public String getProviderAccountRef() {
        return providerAccountRef;
    }

    public String getRequestNo() {
        return requestNo;
    }

    public String getProviderTransactionNo() {
        return providerTransactionNo;
    }

    public Long getAmount() {
        return amount;
    }

    public AttemptStatus getStatus() {
        return status;
    }

    public LocalDateTime getRequestAt() {
        return requestAt;
    }

    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getRequestSnapshot() {
        return requestSnapshot;
    }

    public String getResponseSnapshot() {
        return responseSnapshot;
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
}
