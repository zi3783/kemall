package com.kemall.pay.payment.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;
import com.kemall.pay.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.pay.outbox.domain.model.OutboxMessage;
import com.kemall.pay.outbox.domain.repository.OutboxRepository;
import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;
import com.kemall.pay.payment.domain.gateway.AccountFundGateway;
import com.kemall.pay.payment.domain.gateway.PayProviderGateway;
import com.kemall.pay.payment.domain.gateway.ProviderRefundRequest;
import com.kemall.pay.payment.domain.gateway.ProviderRefundResult;
import com.kemall.pay.payment.domain.model.IdempotencyRecord;
import com.kemall.pay.payment.domain.model.IdempotencyStatus;
import com.kemall.pay.payment.domain.model.PayOperation;
import com.kemall.pay.payment.domain.model.Payment;
import com.kemall.pay.payment.domain.model.PaymentAttempt;
import com.kemall.pay.payment.domain.model.Refund;
import com.kemall.pay.payment.domain.model.RefundAttempt;
import com.kemall.pay.payment.domain.model.RefundStatus;
import com.kemall.pay.payment.domain.repository.IdempotencyRepository;
import com.kemall.pay.payment.domain.repository.PaymentAttemptRepository;
import com.kemall.pay.payment.domain.repository.PaymentRepository;
import com.kemall.pay.payment.domain.repository.RefundAttemptRepository;
import com.kemall.pay.payment.domain.repository.RefundRepository;
import com.kemall.pay.payment.domain.service.IdempotencyDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 退款应用服务：预占 → 通道执行 → 结算。
 *
 * <p>两段事务（远程调用不在 DB 事务内），加锁顺序统一为 <b>payment → refund → refund_attempt</b>：</p>
 * <pre>
 * T1：payment FOR UPDATE → 校验可退 → 已有退款单则续跑/幂等返回，否则新建 refund + attempt
 *      → payment.reserveRefund(refunding_amount += amount) → commit
 * 远程 providerGateway.refund()
 * T2：payment FOR UPDATE → refund FOR UPDATE → attempt FOR UPDATE
 *      → attempt/refund 终态 + payment 结算(commitRefund / releaseRefund) → outbox → commit
 * </pre>
 *
 * <p>幂等三重兜底：idempotency_record(CREATE_REFUND, key) + refund.uk_tenant_trade_refund_order
 * + payment 行锁串行化。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayRefundAppService {

    private static final String RESOURCE_REFUND = "REFUND";

    /** 无支付成功回执时的退款通道缺省值（桩实现） */
    private static final String DEFAULT_PROVIDER_TYPE = "STUB";

    /** 余额支付方式标识（payment.payment_method） */
    private static final String PAYMENT_METHOD_BALANCE = "BALANCE";

    private final PaymentRepository paymentRepository;
    private final PaymentAttemptRepository paymentAttemptRepository;
    private final RefundRepository refundRepository;
    private final RefundAttemptRepository refundAttemptRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final OutboxRepository outboxRepository;
    private final PayProviderGateway providerGateway;
    private final ObjectMapper objectMapper;
    private final OutboxImmediateTrigger outboxImmediateTrigger;

    /**
     * 自身代理：段①/段② 事务方法必须经由代理调用才生效
     * （同类自调用不经过 Spring 代理，{@code @Transactional} 会失效）。
     */
    private final ObjectProvider<PayRefundAppService> selfProvider;

    // ------------------------------------------------------------------
    // 发起退款
    // ------------------------------------------------------------------

    /**
     * 发起退款（幂等）：同幂等键重复调用返回首次结果，不重复向通道发起。
     */
    public RefundRpcInfo refund(String idempotencyKey, RefundRpcRequest request) {
        validate(request);
        String paymentNo = request.getPaymentNo();
        Payment payment = paymentRepository.findByPaymentNo(paymentNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", paymentNo)));
        String key = hasText(idempotencyKey) ? idempotencyKey : request.getTradeRefundNo();
        String requestHash = IdempotencyDomainService.hashRequest("CREATE_REFUND", paymentNo,
                String.valueOf(request.getTradeRefundOrderId()), String.valueOf(request.getRefundAmount()));

        IdempotencyRecord gate = registerGate(payment.getTenantId(), key, requestHash);
        if (gate == null) {
            return replayRefundInfo(payment.getTenantId(), key);
        }

        // 段①：预占 + 建单（payment → refund → attempt）
        RefundSeed seed = selfProvider.getObject().prepareRefundTx(paymentNo, payment.getTenantId(), request);

        RefundRpcInfo info;
        if (seed.skipExecution()) {
            // 该 Trade 退款单已成功：直接返回结果，不再调用通道
            info = toRpcInfo(seed.refund(), payment);
        } else {
            ProviderRefundResult result;
            try {
                result = providerGateway.refund(buildGatewayRequest(seed.refund(), seed.attempt()));
            } catch (Exception e) {
                log.error("[PAY][REFUND] 通道退款抛异常 refundNo={} paymentNo={}",
                        seed.refund().getRefundNo(), paymentNo, e);
                result = ProviderRefundResult.unknown(buildErrorRaw(e));
            }
            // 段②：结算
            info = selfProvider.getObject()
                    .completeRefundTx(seed.refund().getRefundNo(), seed.attempt().getId(), result);
        }

        gate.markSuccess(toJson(info), RESOURCE_REFUND, seed.refund().getRefundNo());
        idempotencyRepository.update(gate);
        // 段② 已提交：立即投递退款结果事件（留口，交易侧仅记日志）
        outboxImmediateTrigger.trigger();
        log.info("[PAY][REFUND] 退款完成 refundNo={} tradeRefundNo={} status={} amount={}",
                info.getRefundNo(), request.getTradeRefundNo(), info.getRefundStatus(), info.getRefundAmount());
        return info;
    }

    // ------------------------------------------------------------------
    // 段① 事务
    // ------------------------------------------------------------------

    /**
     * 段①：锁 payment → 校验 → 新建或续跑退款单 → 预占退款金额。
     */
    @Transactional(rollbackFor = Exception.class)
    public RefundSeed prepareRefundTx(String paymentNo, long tenantId, RefundRpcRequest request) {
        Payment payment = paymentRepository.findByPaymentNoForUpdate(paymentNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", paymentNo)));

        Refund existing = refundRepository.findByTradeRefundOrderForUpdate(tenantId,
                request.getTradeRefundOrderId()).orElse(null);
        if (existing != null) {
            if (!existing.getPaymentNo().equals(paymentNo)
                    || !existing.getRefundAmount().equals(request.getRefundAmount())) {
                throw new PayBusinessException(PayErrorCode.PAY_REFUND_STATUS_INVALID,
                        Map.of("refundNo", existing.getRefundNo(), "rule",
                                "trade refund order bound to different payment or amount"));
            }
            if (existing.isSuccess()) {
                return new RefundSeed(existing, null, true);
            }
            if (existing.getStatus() == RefundStatus.UNKNOWN) {
                // 结果未知：本次不重复执行（防重复退款），原样返回由定时任务用同身份收敛后补发结果事件
                log.warn("[PAY][REFUND] 退款结果未知，返回既有状态等待收敛 refundNo={}", existing.getRefundNo());
                return new RefundSeed(existing, null, true);
            }
            if (!existing.getStatus().isResumable()) {
                // 3 明确失败 / 4 已关闭：幂等返回既有终态（结果事件已在当时投递）
                return new RefundSeed(existing, null, true);
            }
            // 续跑：复用进行中的尝试，或新建 attempt(max+1)
            RefundAttempt attempt = refundAttemptRepository
                    .findPendingOrProcessingForUpdate(existing.getId())
                    .map(current -> {
                        current.beginExecute(buildRequestSnapshot(current, existing));
                        refundAttemptRepository.update(current);
                        return current;
                    })
                    .orElseGet(() -> startAttempt(existing, payment));
            existing.markProcessing();
            refundRepository.update(existing);
            return new RefundSeed(existing, attempt, false);
        }

        // 新建退款单：先预占资金，再落单
        payment.reserveRefund(request.getRefundAmount());
        paymentRepository.update(payment);

        Refund refund = Refund.create(IdWorker.getId(), tenantId, refundNoOf(),
                request.getTradeRefundOrderId(), request.getTradeRefundNo(), payment.getId(), paymentNo,
                request.getCurrency(), request.getRefundAmount(), request.getReason());
        refundRepository.save(refund);
        RefundAttempt attempt = startAttempt(refund, payment);
        log.info("[PAY][REFUND] 退款单已建立 refundNo={} tradeRefundNo={} amount={}",
                refund.getRefundNo(), refund.getTradeRefundNo(), refund.getRefundAmount());
        return new RefundSeed(refund, attempt, false);
    }

    // ------------------------------------------------------------------
    // 段② 事务
    // ------------------------------------------------------------------

    /**
     * 段②：结算（attempt / refund 终态 + payment 资金结算 + outbox）。
     *
     * <p>加锁顺序与段① 一致：payment → refund → attempt。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public RefundRpcInfo completeRefundTx(String refundNo, long attemptId, ProviderRefundResult result) {
        // 非锁定读取 paymentNo（不参与加锁顺序）
        Refund snapshot = refundRepository.findByRefundNo(refundNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("refundNo", refundNo)));

        Payment payment = paymentRepository.findByPaymentNoForUpdate(snapshot.getPaymentNo())
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", snapshot.getPaymentNo())));
        Refund refund = refundRepository.findByRefundNoForUpdate(refundNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("refundNo", refundNo)));
        RefundAttempt attempt = refundAttemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                        Map.of("attemptId", attemptId, "rule", "refund attempt missing")));

        boolean success;
        switch (result.getOutcome()) {
            case ProviderRefundResult.OUTCOME_SUCCESS -> {
                attempt.markSuccess(result.getProviderTransactionNo(), result.getRawResponse());
                refund.markSuccess();
                payment.commitRefund(refund.getRefundAmount());
                success = true;
            }
            case ProviderRefundResult.OUTCOME_FAILED -> {
                attempt.markFailed(result.getErrorCode(), result.getErrorMessage(), result.getRawResponse());
                refund.markFailed(result.getErrorMessage());
                // 明确失败：释放预占，payment.status 不动
                payment.releaseRefund(refund.getRefundAmount());
                success = false;
            }
            default -> {
                attempt.markUnknown(result.getRawResponse());
                refund.markUnknown("通道结果未知，预占保持，须同 request_no 查询确认");
                // 结果未知：预占保持
                success = false;
            }
        }
        refundAttemptRepository.update(attempt);
        refundRepository.update(refund);
        paymentRepository.update(payment);

        if (success || result.isFailed()) {
            // 退款目标账户 = 原支付成功 attempt 的通道账户回执（余额退款入账凭据）
            PaymentAttempt paymentSuccessAttempt =
                    paymentAttemptRepository.findSuccessByPaymentId(payment.getId()).orElse(null);
            appendRefundResultOutbox(refund, payment, attempt, paymentSuccessAttempt);
        }
        return toRpcInfo(refund, payment);
    }

    // ------------------------------------------------------------------
    // 未知结果收敛（定时任务调用）
    // ------------------------------------------------------------------

    /**
     * 收敛结果未知的退款单（定时任务调用）：新建 attempt(max+1) 重跑通道执行，
     * 结果落库并在成功/失败时补发 {@code REFUND_RESULT} 事件。
     *
     * <p>安全性：退款单已是 UNKNOWN（同一 Trade 退款单唯一），重跑不改变业务身份；
     * 通道侧幂等由退款单号/账户幂等键保证。再次未知则继续等待下一轮扫描。</p>
     *
     * @return 本次结果；退款单不存在或已非 UNKNOWN 时返回 null（无需处理）
     */
    public RefundRpcInfo retryUnknownRefund(String refundNo) {
        RefundRetrySeed seed = selfProvider.getObject().prepareUnknownRetryTx(refundNo);
        if (seed == null) {
            return null;
        }
        ProviderRefundResult result;
        try {
            result = providerGateway.refund(buildGatewayRequest(seed.refund(), seed.attempt()));
        } catch (Exception e) {
            log.error("[PAY][REFUND] 未知结果收敛重试抛异常 refundNo={}", refundNo, e);
            result = ProviderRefundResult.unknown(buildErrorRaw(e));
        }
        RefundRpcInfo info = selfProvider.getObject()
                .completeRefundTx(seed.refund().getRefundNo(), seed.attempt().getId(), result);
        outboxImmediateTrigger.trigger();
        log.info("[PAY][REFUND] 未知结果收敛完成 refundNo={} status={}", refundNo, info.getRefundStatus());
        return info;
    }

    /**
     * 未知结果收敛段①：退款单仍为 UNKNOWN 时新建 attempt 并置处理中（行锁串行化）。
     */
    @Transactional(rollbackFor = Exception.class)
    public RefundRetrySeed prepareUnknownRetryTx(String refundNo) {
        Refund refund = refundRepository.findByRefundNoForUpdate(refundNo).orElse(null);
        if (refund == null || refund.getStatus() != RefundStatus.UNKNOWN) {
            return null;
        }
        Payment payment = paymentRepository.findByPaymentNo(refund.getPaymentNo()).orElse(null);
        String providerType = payment == null ? DEFAULT_PROVIDER_TYPE : refundProviderType(payment);
        int nextNo = refundAttemptRepository.findMaxAttemptNo(refund.getId()).orElse(0) + 1;
        RefundAttempt attempt = RefundAttempt.pending(IdWorker.getId(), refund.getTenantId(),
                refund.getId(), refund.getRefundNo(), nextNo, refund.getRefundAmount(), providerType);
        attempt.beginExecute(buildRequestSnapshot(attempt, refund));
        refundAttemptRepository.save(attempt);
        refund.markProcessing();
        refundRepository.update(refund);
        return new RefundRetrySeed(refund, attempt);
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /**
     * 新建并启动一次退款执行（PENDING → PROCESSING）。
     *
     * <p>通道判定见 {@link #refundProviderType}：原支付走余额通道则退款同为 ACCOUNT，
     * 其余走桩实现。</p>
     */
    private RefundAttempt startAttempt(Refund refund, Payment payment) {
        int nextNo = refundAttemptRepository.findMaxAttemptNo(refund.getId()).orElse(0) + 1;
        RefundAttempt attempt = RefundAttempt.pending(IdWorker.getId(), refund.getTenantId(),
                refund.getId(), refund.getRefundNo(), nextNo, refund.getRefundAmount(),
                refundProviderType(payment));
        attempt.beginExecute(buildRequestSnapshot(attempt, refund));
        refundAttemptRepository.save(attempt);
        return attempt;
    }

    /**
     * 退款通道判定：原支付成功 attempt 的通道优先（实际收单通道）；
     * 无回执时余额支付方式（BALANCE）→ ACCOUNT，其余走桩。
     */
    private String refundProviderType(Payment payment) {
        String successProviderType = paymentAttemptRepository.findSuccessByPaymentId(payment.getId())
                .map(PaymentAttempt::getProviderType)
                .orElse(null);
        if (AccountFundGateway.PROVIDER_TYPE_ACCOUNT.equals(successProviderType)) {
            return successProviderType;
        }
        return PAYMENT_METHOD_BALANCE.equals(payment.getPaymentMethod())
                ? AccountFundGateway.PROVIDER_TYPE_ACCOUNT : DEFAULT_PROVIDER_TYPE;
    }

    private ProviderRefundRequest buildGatewayRequest(Refund refund, RefundAttempt attempt) {
        ProviderRefundRequest req = new ProviderRefundRequest();
        req.setProviderType(attempt.getProviderType());
        req.setRequestNo(attempt.getRequestNo());
        req.setRefundNo(refund.getRefundNo());
        req.setPaymentNo(refund.getPaymentNo());
        req.setTenantId(refund.getTenantId());
        req.setAmount(refund.getRefundAmount());
        req.setAttemptNo(attempt.getAttemptNo());
        req.setCurrency(refund.getCurrency());
        return req;
    }

    private String buildRequestSnapshot(RefundAttempt attempt, Refund refund) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("refundNo", refund.getRefundNo());
        snap.put("tradeRefundNo", refund.getTradeRefundNo());
        snap.put("paymentNo", refund.getPaymentNo());
        snap.put("attemptNo", attempt.getAttemptNo());
        snap.put("requestNo", attempt.getRequestNo());
        snap.put("providerType", attempt.getProviderType());
        snap.put("amount", refund.getRefundAmount());
        snap.put("currency", refund.getCurrency());
        return toJson(snap);
    }

    private String buildErrorRaw(Exception e) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("providerType", DEFAULT_PROVIDER_TYPE);
        snap.put("errorClass", e.getClass().getName());
        snap.put("errorMessage", e.getMessage());
        return toJson(snap);
    }

    /**
     * 退款结果 outbox（与 refund/payment 同一本地事务落库）。
     *
     * <p>余额退款消费契约：providerType=ACCOUNT 且 refundStatus=2 时，
     * 账户服务按 accountId + refundNo 幂等入账（uk_business_event）。</p>
     */
    private void appendRefundResultOutbox(Refund refund, Payment payment, RefundAttempt attempt,
                                          PaymentAttempt paymentSuccessAttempt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("refundNo", refund.getRefundNo());
        payload.put("tradeRefundOrderId", refund.getTradeRefundOrderId());
        payload.put("tradeRefundNo", refund.getTradeRefundNo());
        payload.put("tenantId", refund.getTenantId());
        payload.put("paymentNo", refund.getPaymentNo());
        payload.put("refundAmount", refund.getRefundAmount());
        payload.put("refundStatus", refund.getStatus().code());
        payload.put("currency", refund.getCurrency());
        payload.put("providerType", attempt.getProviderType());
        payload.put("paymentMethod", payment.getPaymentMethod());
        payload.put("accountId", paymentSuccessAttempt == null
                ? null : paymentSuccessAttempt.getProviderAccountRef());
        payload.put("refundedAmount", payment.getRefundedAmount());
        payload.put("paymentStatus", payment.getStatus().code());
        payload.put("successAtMillis", refund.getSuccessAt() == null ? null
                : refund.getSuccessAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        outboxRepository.save(OutboxMessage.refundResult(
                OutboxMessage.refundResultEventId(refund.getRefundNo()),
                refund.getTenantId(), refund.getId(), refund.getRefundNo(), toJson(payload)));
    }

    private IdempotencyRecord registerGate(long tenantId, String key, String requestHash) {
        IdempotencyRecord gate = IdempotencyRecord.start(IdWorker.getId(), tenantId,
                PayOperation.CREATE_REFUND, key, requestHash);
        if (idempotencyRepository.insertIfAbsent(gate)) {
            return gate;
        }
        IdempotencyRecord existing = idempotencyRepository
                .findForUpdate(tenantId, PayOperation.CREATE_REFUND, key)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_IN_PROGRESS,
                        Map.of("key", key)));
        if (!existing.isSameRequest(requestHash)) {
            throw new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_CONFLICT,
                    Map.of("key", key));
        }
        if (existing.isSuccess()) {
            return null;
        }
        if (existing.getStatus() == IdempotencyStatus.FINAL_FAILURE) {
            throw new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_FAILED, Map.of("key", key));
        }
        return existing;
    }

    private RefundRpcInfo replayRefundInfo(long tenantId, String key) {
        IdempotencyRecord existing = idempotencyRepository
                .findForUpdate(tenantId, PayOperation.CREATE_REFUND, key)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_IN_PROGRESS,
                        Map.of("key", key)));
        return readJson(existing.getResponseJson(), RefundRpcInfo.class);
    }

    private RefundRpcInfo toRpcInfo(Refund refund, Payment payment) {
        RefundRpcInfo info = new RefundRpcInfo();
        info.setRefundNo(refund.getRefundNo());
        info.setPaymentNo(refund.getPaymentNo());
        info.setRefundAmount(refund.getRefundAmount());
        info.setRefundedAmount(payment.getRefundedAmount());
        info.setRefundStatus(refund.getStatus() == null ? null : refund.getStatus().code());
        return info;
    }

    private static void validate(RefundRpcRequest request) {
        if (request == null) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED, Map.of("rule", "request required"));
        }
        if (request.getTenantId() == null || request.getTenantId() <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED, Map.of("rule", "tenantId required"));
        }
        if (!hasText(request.getPaymentNo())) {
            throw new PayBusinessException(PayErrorCode.PAY_NOT_FOUND, Map.of("rule", "paymentNo required"));
        }
        if (request.getTradeRefundOrderId() == null || request.getTradeRefundOrderId() <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "tradeRefundOrderId required"));
        }
        if (!hasText(request.getTradeRefundNo())) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "tradeRefundNo required"));
        }
        if (request.getRefundAmount() == null || request.getRefundAmount() <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID,
                    Map.of("refundAmount", String.valueOf(request.getRefundAmount())));
        }
        if (!hasText(request.getCurrency())) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID, Map.of("rule", "currency required"));
        }
    }

    /**
     * Pay 退款单号：RF + 雪花 ID。
     */
    private static String refundNoOf() {
        return "RF" + IdWorker.getId();
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED, Map.of("rule", "serialize failed"));
        }
    }

    private <T> T readJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_FAILED,
                    Map.of("rule", "idempotency response unreadable"));
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /**
     * 段① 结果：退款单 + 本次执行尝试；skipExecution=true 表示该退款单已成功，无需再调通道。
     */
    public record RefundSeed(Refund refund, RefundAttempt attempt, boolean skipExecution) {
    }

    /**
     * 未知结果收敛段① 结果：退款单 + 新建的执行尝试。
     */
    public record RefundRetrySeed(Refund refund, RefundAttempt attempt) {
    }
}
