package com.kemall.pay.payment.domain.model;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 支付执行尝试（pay_db.payment_attempt）。
 *
 * <p>与 Trade 侧 order_payment_record 一一对应：Trade 每次「重新支付」在本支付单下
 * 新增一个 attempt（attempt_no 递增），{@code request_no} 每次尝试生成一次并重复使用
 * （执行方按该值原子去重）。</p>
 *
 * <p>本期只做创建：支付通道执行（调用账户/微信/支付宝适配器）在后续阶段补，
 * 因此 attempt 初始为 0 待执行，provider_type 为未定占位。</p>
 */
public class PaymentAttempt {

    /** 支付方式尚未选择时的执行适配器占位值（真实执行前回填） */
    public static final String PROVIDER_TYPE_UNDECIDED = "UNDECIDED";

    private Long id;

    private Long tenantId;

    private Long paymentId;

    private String paymentNo;

    /** 本支付单内执行序号，从 1 开始 */
    private Integer attemptNo;

    private String providerType;

    private String providerAccountRef;

    /** Pay 生成的执行幂等号，重试保持不变 */
    private String requestNo;

    private String providerTransactionNo;

    private Long amount;

    private AttemptStatus status;

    private LocalDateTime requestAt;

    private LocalDateTime finishedAt;

    private String errorCode;

    private String errorMessage;

    /** 执行请求快照（JSON，落库留痕，不参与业务逻辑） */
    private String requestSnapshot;

    /** 执行响应快照（JSON，落库留痕，不参与业务逻辑） */
    private String responseSnapshot;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 创建待执行的支付尝试。
     */
    public static PaymentAttempt pending(Long id, Long tenantId, Long paymentId, String paymentNo,
                                         int attemptNo, long amount) {
        if (tenantId == null || tenantId <= 0 || paymentId == null || paymentId <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "attempt requires payment"));
        }
        if (attemptNo <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_STATUS_INVALID,
                    Map.of("attemptNo", attemptNo));
        }
        if (amount <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID, Map.of("amount", amount));
        }
        PaymentAttempt attempt = new PaymentAttempt();
        attempt.id = id;
        attempt.tenantId = tenantId;
        attempt.paymentId = paymentId;
        attempt.paymentNo = paymentNo;
        attempt.attemptNo = attemptNo;
        attempt.providerType = PROVIDER_TYPE_UNDECIDED;
        attempt.requestNo = requestNoOf(paymentNo, attemptNo);
        attempt.amount = amount;
        attempt.status = AttemptStatus.PENDING;
        return attempt;
    }

    /**
     * 持久化重建。
     */
    public static PaymentAttempt restore(Long id, Long tenantId, Long paymentId, String paymentNo,
                                         Integer attemptNo, String providerType, String providerAccountRef,
                                         String requestNo, String providerTransactionNo, Long amount,
                                         Integer status, LocalDateTime requestAt, LocalDateTime finishedAt,
                                         String errorCode, String errorMessage,
                                         String requestSnapshot, String responseSnapshot) {
        PaymentAttempt attempt = new PaymentAttempt();
        attempt.id = id;
        attempt.tenantId = tenantId;
        attempt.paymentId = paymentId;
        attempt.paymentNo = paymentNo;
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

    // ------------------------------------------------------------------
    // 执行状态转移（严格状态机：仅允许单向转移，禁止已终态再改）
    // ------------------------------------------------------------------

    /**
     * 开始执行：PENDING → PROCESSING。
     *
     * <p>调用方须先锁定本 attempt 行（仓储层 select ... FOR UPDATE），
     * 确保无并发执行路径竞争。</p>
     *
     * @param providerType 支付通道类型（桩实现 = STUB）
     */
    public void beginExecute(String providerType, String requestSnapshot) {
        if (status != AttemptStatus.PENDING) {
            throw new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                    Map.of("attemptNo", attemptNo, "current", status.code(), "target", AttemptStatus.PROCESSING.code()));
        }
        this.providerType = providerType;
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
                    Map.of("attemptNo", attemptNo, "current", status.code(), "target", AttemptStatus.SUCCESS.code()));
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
                    Map.of("attemptNo", attemptNo, "current", status.code(), "target", AttemptStatus.FAILED.code()));
        }
        this.status = AttemptStatus.FAILED;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.finishedAt = LocalDateTime.now();
        this.responseSnapshot = responseSnapshot;
    }

    /**
     * 标记结果未知：PROCESSING → UNKNOWN（需要同 request_no 后续查询确认）。
     */
    public void markUnknown(String responseSnapshot) {
        if (status != AttemptStatus.PROCESSING) {
            throw new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                    Map.of("attemptNo", attemptNo, "current", status.code(), "target", AttemptStatus.UNKNOWN.code()));
        }
        this.status = AttemptStatus.UNKNOWN;
        this.finishedAt = LocalDateTime.now();
        this.responseSnapshot = responseSnapshot;
    }

    /**
     * 未知结果收敛为成功：UNKNOWN → SUCCESS（同 request_no 查询/重试证实成功，如冻结已被核销）。
     */
    public void confirmSuccessFromUnknown(String providerTransactionNo, String responseSnapshot) {
        if (status != AttemptStatus.UNKNOWN) {
            throw new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                    Map.of("attemptNo", attemptNo, "current", status.code(), "target", AttemptStatus.SUCCESS.code()));
        }
        this.status = AttemptStatus.SUCCESS;
        this.providerTransactionNo = providerTransactionNo;
        this.finishedAt = LocalDateTime.now();
        this.responseSnapshot = responseSnapshot;
    }

    /**
     * 绑定通道账户引用（余额通道 = 账户 ID，退款入账目标凭据）；
     * 由执行结果回执填充，UNKNOWN/SUCCESS/FAILED 各结果态均可携带。
     */
    public void bindProviderAccountRef(String providerAccountRef) {
        if (providerAccountRef == null || providerAccountRef.isBlank()) {
            return;
        }
        this.providerAccountRef = providerAccountRef;
    }

    /**
     * 执行幂等号：支付单号 + 执行序号（支付单号全局唯一，故 request_no 全局唯一）。
     */
    public static String requestNoOf(String paymentNo, int attemptNo) {
        return paymentNo + "-" + attemptNo;
    }

    public Long getId() {
        return id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public String getPaymentNo() {
        return paymentNo;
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
