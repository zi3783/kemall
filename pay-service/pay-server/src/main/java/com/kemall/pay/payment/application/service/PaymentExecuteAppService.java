package com.kemall.pay.payment.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.account.api.rpc.dto.FundOperationRpcResult;
import com.kemall.account.api.rpc.dto.FundRpcResult;
import com.kemall.pay.api.rpc.dto.ExecutePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.PaymentAttemptRpcInfo;
import com.kemall.pay.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.pay.outbox.domain.model.OutboxMessage;
import com.kemall.pay.outbox.domain.repository.OutboxRepository;
import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;
import com.kemall.pay.payment.domain.gateway.AccountFundGateway;
import com.kemall.pay.payment.domain.gateway.PayProviderGateway;
import com.kemall.pay.payment.domain.gateway.ProviderExecuteRequest;
import com.kemall.pay.payment.domain.gateway.ProviderExecuteResult;
import com.kemall.pay.payment.domain.model.AttemptStatus;
import com.kemall.pay.payment.domain.model.IdempotencyRecord;
import com.kemall.pay.payment.domain.model.IdempotencyStatus;
import com.kemall.pay.payment.domain.model.PayOperation;
import com.kemall.pay.payment.domain.model.Payment;
import com.kemall.pay.payment.domain.model.PaymentAttempt;
import com.kemall.pay.payment.domain.model.PaymentStatus;
import com.kemall.pay.payment.domain.repository.IdempotencyRepository;
import com.kemall.pay.payment.domain.repository.PaymentAttemptRepository;
import com.kemall.pay.payment.domain.repository.PaymentRepository;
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
 * 支付执行应用服务：驱动 attempt 向支付通道发起执行。
 *
 * <p>与 {@link PaymentAppService} 同属支付子域，职责分离：后者管「创建/关单」，
 * 本服务管「发起执行 / 重新支付」。</p>
 *
 * <h3>两段事务模式（远程调用不在 DB 事务内）</h3>
 * <pre>
 * T1 事务内：幂等门闩 → 行锁 → attempt.beginExecute + payment.markCharging → commit
 *          ↓
 * 远程调用 PayProviderGateway.execute（桩实现 = STUB，真实通道 = 微信/支付宝/...）
 *          ↓
 * T2 事务内：按 attempt_id 锁行 → attempt 终态转移 → payment 推进 → 写 outbox → commit
 * </pre>
 *
 * <p>竞态收敛：</p>
 * <ul>
 *   <li>同 attempt 幂等执行（幂等门闩 + 状态机校验）</li>
 *   <li>同 payment 同一时刻只存在一个「待执行/处理中」attempt（payment 行锁 + FOR UPDATE 查）</li>
 *   <li>状态机严格单向转移：PENDING → PROCESSING → SUCCESS/FAILED/UNKNOWN</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentExecuteAppService {

    private static final String RESOURCE_ATTEMPT = "PAYMENT_ATTEMPT";

    /** 余额支付通道类型（与账户通道网关一致） */
    private static final String PROVIDER_TYPE_ACCOUNT = AccountFundGateway.PROVIDER_TYPE_ACCOUNT;

    /** 余额支付业务类型（账户侧冻结/核销/解冻命令） */
    private static final String BUSINESS_TYPE_PAYMENT = "PAYMENT";

    /** 账户侧幂等键后缀：核销 / 解冻 */
    private static final String CAPTURE_SUFFIX = "-CAPTURE";
    private static final String RELEASE_SUFFIX = "-RELEASE";

    /** 账户侧操作类型（queryOperation 收敛用） */
    private static final String OP_FREEZE = "FREEZE";
    private static final String OP_CAPTURE = "CAPTURE_FROZEN";
    private static final String OP_STATUS_SUCCESS = "SUCCESS";

    private final PaymentRepository paymentRepository;
    private final PaymentAttemptRepository attemptRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final OutboxRepository outboxRepository;
    private final PayProviderGateway providerGateway;
    private final AccountFundGateway accountFundGateway;
    private final ObjectMapper objectMapper;
    private final OutboxImmediateTrigger outboxImmediateTrigger;

    /**
     * 自身代理：段①/段② 事务方法必须经由代理调用才生效
     * （同类自调用不经过 Spring 代理，{@code @Transactional} 会失效）。
     */
    private final ObjectProvider<PaymentExecuteAppService> selfProvider;

    // ------------------------------------------------------------------
    // 发起支付执行（驱动指定 attempt）
    // ------------------------------------------------------------------

    /**
     * 发起支付执行（幂等）。
     *
     * <p>用于 C 端用户点击「立即支付」后，驱动「待执行/处理中」的 attempt 向通道发起执行。</p>
     */
    public PaymentAttemptRpcInfo executePayment(String idempotencyKey, ExecutePaymentRpcRequest request) {
        if (request == null || !hasText(request.getPaymentNo())) {
            throw new PayBusinessException(PayErrorCode.PAY_NOT_FOUND, Map.of("rule", "paymentNo required"));
        }
        String paymentNo = request.getPaymentNo();
        // 先拿 payment 取 tenantId（非锁定读，不影响后续加锁顺序）
        Payment payment = paymentRepository.findByPaymentNo(paymentNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", paymentNo)));
        String key = hasText(idempotencyKey) ? idempotencyKey : paymentNo;
        String requestHash = IdempotencyDomainService.hashRequest("EXECUTE_PAYMENT", paymentNo,
                String.valueOf(request.getAttemptNo()));

        // 门闩登记
        IdempotencyRecord gate = registerGate(payment.getTenantId(), PayOperation.EXECUTE_PAYMENT, key, requestHash);
        if (gate == null) {
            return replayAttemptInfo(payment.getTenantId(), key);
        }

        // 确定 attempt：显式 attemptNo 或取 pending/processing
        int attemptNo = resolveAttemptNo(payment.getId(), payment.getTenantId(), paymentNo, request.getAttemptNo());

        // 段①：标记执行开始（commit 后才释放行锁，网关调用在事务外）
        PaymentAttempt attempt = selfProvider.getObject()
                .beginExecuteTx(paymentNo, payment.getTenantId(), attemptNo,
                        request.getProviderType(), request.getPaymentMethod());

        // 远程调用（不在事务内；桩实现为本地调用）
        ProviderExecuteResult result;
        try {
            result = providerGateway.execute(buildGatewayRequest(attempt, payment));
        } catch (Exception e) {
            log.error("[PAY][EXECUTE] 通道执行抛异常 attemptNo={} paymentNo={}", attemptNo, paymentNo, e);
            result = ProviderExecuteResult.unknown(buildErrorRaw(e));
        }

        // 段②：按结果转移终态 + 写 outbox
        PaymentAttemptRpcInfo info = selfProvider.getObject()
                .completeExecuteTx(attempt.getId(), attempt.getTenantId(), result);

        gate.markSuccess(toJson(info), RESOURCE_ATTEMPT, paymentNo + ":" + attemptNo);
        idempotencyRepository.update(gate);
        // 段② 已提交：立即投递支付结果事件（SUCCESS / FAILED），交易侧毫秒级入账
        outboxImmediateTrigger.trigger();
        return info;
    }

    // ------------------------------------------------------------------
    // 重新支付（无进行中 attempt 时新建 max+1 并执行）
    // ------------------------------------------------------------------

    /**
     * 重新支付（幂等）。
     *
     * <p>语义：若同 payment 下已存在「待执行/处理中」的 attempt，抛 46024 拒绝（调用方应等待或查询该 attempt 结果）；
     * 否则新建 max+1 的 attempt 并立即执行。</p>
     *
     * <p>余额通道收敛：最新 attempt 为 ACCOUNT + UNKNOWN 时，先按其 request_no 查询账户侧
     * 资金状态——已核销直接确认成功推进 payment（返回该 attempt 信息，不新建）；
     * 仅冻结在途先解冻再新建；解冻未确认则拒绝本次重新支付（避免双冻结）。</p>
     */
    public PaymentAttemptRpcInfo repayPayment(String idempotencyKey, String paymentNo, String providerType,
                                              String paymentMethod) {
        if (!hasText(paymentNo)) {
            throw new PayBusinessException(PayErrorCode.PAY_NOT_FOUND, Map.of("rule", "paymentNo required"));
        }
        // 非锁定读 payment 取 tenantId
        Payment snapshot = paymentRepository.findByPaymentNo(paymentNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", paymentNo)));
        if (snapshot.isClosed()) {
            throw new PayBusinessException(PayErrorCode.PAY_CLOSE_CONFLICT,
                    Map.of("paymentNo", paymentNo, "rule", "closed payment cannot repay"));
        }
        String key = hasText(idempotencyKey) ? idempotencyKey : "REPAY:" + paymentNo;
        String requestHash = IdempotencyDomainService.hashRequest("REPAY_PAYMENT", paymentNo);

        IdempotencyRecord gate = registerGate(snapshot.getTenantId(), PayOperation.REPAY_PAYMENT, key, requestHash);
        if (gate == null) {
            return replayAttemptInfo(snapshot.getTenantId(), key);
        }

        // 余额通道收敛：上一 attempt 结果未知时先收敛资金状态（已核销 → 直接成功返回）
        PaymentAttemptRpcInfo converged = convergeBalanceAttempt(snapshot);
        if (converged != null) {
            gate.markSuccess(toJson(converged), RESOURCE_ATTEMPT,
                    snapshot.getPaymentNo() + ":" + converged.getAttemptNo());
            idempotencyRepository.update(gate);
            outboxImmediateTrigger.trigger();
            return converged;
        }

        // 段①：锁 payment + 检查无 pending/processing + 新建 attempt + 置 payment 为 CHARGING
        RepaySeeding seed = selfProvider.getObject()
                .repaySeedTx(paymentNo, snapshot.getTenantId(), providerType, paymentMethod);

        // 远程调用
        ProviderExecuteResult result;
        try {
            result = providerGateway.execute(buildGatewayRequest(seed.attempt(), seed.payment()));
        } catch (Exception e) {
            log.error("[PAY][REPAY] 通道执行抛异常 attemptNo={} paymentNo={}", seed.attempt().getAttemptNo(), paymentNo, e);
            result = ProviderExecuteResult.unknown(buildErrorRaw(e));
        }

        // 段②：转移终态 + outbox
        PaymentAttemptRpcInfo info = selfProvider.getObject()
                .completeExecuteTx(seed.attempt().getId(), seed.attempt().getTenantId(), result);

        gate.markSuccess(toJson(info), RESOURCE_ATTEMPT, paymentNo + ":" + seed.attempt().getAttemptNo());
        idempotencyRepository.update(gate);
        // 段② 已提交：立即投递支付结果事件（SUCCESS / FAILED）
        outboxImmediateTrigger.trigger();
        return info;
    }

    // ------------------------------------------------------------------
    // 段① / 段② 事务方法
    // ------------------------------------------------------------------

    /**
     * 段①：标记执行开始（attempt PENDING → PROCESSING，payment 0待支付 → 1处理中）。
     *
     * <p>行锁范围：attempt + payment（都是 FOR UPDATE，payment 在前 attempt 在后，统一顺序）。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public PaymentAttempt beginExecuteTx(String paymentNo, long tenantId, int attemptNo, String providerType,
                                         String paymentMethod) {
        // 统一加锁顺序：payment → attempt（与其他路径一致，避免死锁）
        Payment payment = paymentRepository.findByPaymentNoForUpdate(paymentNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", paymentNo)));
        if (payment.isClosed()) {
            throw new PayBusinessException(PayErrorCode.PAY_CLOSE_CONFLICT,
                    Map.of("paymentNo", paymentNo, "rule", "closed payment"));
        }
        if (payment.isPaid()) {
            throw new PayBusinessException(PayErrorCode.PAY_EXECUTE_CONFLICT,
                    Map.of("paymentNo", paymentNo, "rule", "already paid"));
        }
        PaymentAttempt attempt = attemptRepository.find(tenantId, payment.getId(), attemptNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                        Map.of("paymentNo", paymentNo, "attemptNo", attemptNo, "rule", "attempt not found")));

        String pt = hasText(providerType) ? providerType : "STUB";
        attempt.beginExecute(pt, buildRequestSnapshot(attempt, payment, paymentMethod));
        attemptRepository.update(attempt);

        if (payment.getStatus() == PaymentStatus.UNPAID) {
            payment.markCharging(hasText(paymentMethod) ? paymentMethod : pt);
            paymentRepository.update(payment);
        }
        return attempt;
    }

    /**
     * 段①：重新支付种子事务——锁 payment → 查无 pending/processing → 新建 attempt(max+1)
     * 并标记执行开始 → payment 置 CHARGING。
     */
    @Transactional(rollbackFor = Exception.class)
    public RepaySeeding repaySeedTx(String paymentNo, long tenantId, String providerType, String paymentMethod) {
        // 锁 payment
        Payment payment = paymentRepository.findByPaymentNoForUpdate(paymentNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", paymentNo)));
        if (payment.isClosed()) {
            throw new PayBusinessException(PayErrorCode.PAY_CLOSE_CONFLICT,
                    Map.of("paymentNo", paymentNo, "rule", "closed payment"));
        }
        if (payment.isPaid()) {
            throw new PayBusinessException(PayErrorCode.PAY_EXECUTE_CONFLICT,
                    Map.of("paymentNo", paymentNo, "rule", "already paid, cannot repay"));
        }
        if (payment.getStatus() == PaymentStatus.CHARGING) {
            // 处理中：检查是否有未完成 attempt
            attemptRepository.findPendingOrProcessingForUpdate(payment.getId()).ifPresent(a -> {
                throw new PayBusinessException(PayErrorCode.PAY_NO_PENDING_ATTEMPT,
                        Map.of("paymentNo", paymentNo, "rule", "has processing attempt",
                                "attemptNo", a.getAttemptNo()));
            });
        }

        // 无未完成 attempt：新建 max+1 并标记执行开始（PROCESSING，与 beginExecuteTx 同语义）
        int nextNo = attemptRepository.findMaxAttemptNo(payment.getId()).orElse(0) + 1;
        PaymentAttempt newAttempt = PaymentAttempt.pending(IdWorker.getId(), tenantId, payment.getId(),
                payment.getPaymentNo(), nextNo, payment.getAmount());
        String pt = hasText(providerType) ? providerType : "STUB";
        newAttempt.beginExecute(pt, buildRequestSnapshot(newAttempt, payment, paymentMethod));
        attemptRepository.save(newAttempt);

        if (payment.getStatus() == PaymentStatus.UNPAID || payment.getStatus() == PaymentStatus.FAILED) {
            payment.markCharging(hasText(paymentMethod) ? paymentMethod : pt);
            paymentRepository.update(payment);
        }
        return new RepaySeeding(newAttempt, payment);
    }

    /**
     * 段②：按 attempt 执行结果转移终态 + payment 推进 + 写 outbox。
     *
     * <p>行锁范围：attempt(id) + payment(按 attempt.paymentId 查)。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public PaymentAttemptRpcInfo completeExecuteTx(long attemptId, long tenantId, ProviderExecuteResult result) {
        // 锁 attempt（FOR UPDATE）
        PaymentAttempt attempt = attemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                        Map.of("attemptId", attemptId, "rule", "attempt missing")));
        // 锁 payment（同一事务，同顺序）
        Payment payment = paymentRepository.findByPaymentNoForUpdate(attempt.getPaymentNo())
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", attempt.getPaymentNo())));

        // 通道账户引用（余额通道 = 账户 ID）随执行结果回填，各结果态均可携带
        attempt.bindProviderAccountRef(result.getProviderAccountRef());

        boolean success;
        switch (result.getOutcome()) {
            case ProviderExecuteResult.OUTCOME_SUCCESS -> {
                attempt.markSuccess(result.getProviderTransactionNo(), result.getRawResponse());
                payment.markPaid(attempt.getAmount());
                success = true;
            }
            case ProviderExecuteResult.OUTCOME_FAILED -> {
                attempt.markFailed(result.getErrorCode(), result.getErrorMessage(), result.getRawResponse());
                // payment 暂不置 FAILED（可能还会重新支付），保持可重试状态
                success = false;
            }
            default -> {
                attempt.markUnknown(result.getRawResponse());
                // UNKNOWN 不推进 payment 状态，待后续同 requestNo 查询确认
                success = false;
            }
        }
        attemptRepository.update(attempt);
        paymentRepository.update(payment);

        // 写 outbox
        if (success) {
            appendPaymentSuccessOutbox(payment, attempt);
        } else if (result.isFailed()) {
            appendPaymentFailedOutbox(payment, attempt);
        }
        // UNKNOWN 不投递事件（Trade 侧看不到；后续查询确认后再补投）

        return toAttemptRpcInfo(attempt, payment);
    }

    // ------------------------------------------------------------------
    // 余额通道收敛（repay 前置 + 未知结果确认）
    // ------------------------------------------------------------------

    /**
     * 段②（收敛）：UNKNOWN attempt 经查询确认成功 → SUCCESS + payment 推进 + outbox。
     *
     * <p>行锁范围与 {@link #completeExecuteTx} 一致：attempt(id) + payment。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public PaymentAttemptRpcInfo confirmExecuteTx(long attemptId, long tenantId,
                                                  ProviderExecuteResult confirmed) {
        PaymentAttempt attempt = attemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                        Map.of("attemptId", attemptId, "rule", "attempt missing")));
        Payment payment = paymentRepository.findByPaymentNoForUpdate(attempt.getPaymentNo())
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", attempt.getPaymentNo())));
        if (attempt.getStatus() == AttemptStatus.SUCCESS) {
            // 并发收敛幂等：已被其他路径确认成功，直接返回当前状态
            return toAttemptRpcInfo(attempt, payment);
        }
        attempt.confirmSuccessFromUnknown(confirmed.getProviderTransactionNo(), confirmed.getRawResponse());
        attempt.bindProviderAccountRef(confirmed.getProviderAccountRef());
        payment.markPaid(attempt.getAmount());
        attemptRepository.update(attempt);
        paymentRepository.update(payment);
        appendPaymentSuccessOutbox(payment, attempt);
        log.info("[PAY][EXECUTE] 未知结果收敛为成功 paymentNo={} attemptNo={} txNo={}",
                attempt.getPaymentNo(), attempt.getAttemptNo(), attempt.getProviderTransactionNo());
        return toAttemptRpcInfo(attempt, payment);
    }

    /**
     * 余额通道收敛：最新 attempt 为 ACCOUNT + UNKNOWN 时按账户侧资金状态收敛。
     *
     * <ul>
     *   <li>核销（CAPTURE_FROZEN）已成功 → 查询确认成功，推进 attempt/payment，返回其 RPC 信息
     *       （不再新建 attempt）；</li>
     *   <li>仅冻结在途（FREEZE 成功且未核销）→ 先解冻（RELEASE），解冻确认成功后返回 null
     *       （继续新建 attempt）；解冻未确认则复核核销，仍未确认则抛 46023 拒绝本次重付；</li>
     *   <li>冻结未成功（不存在 / 失败 / 处理中）→ 返回 null（直接新建，Account 侧幂等键接管）。</li>
     * </ul>
     */
    private PaymentAttemptRpcInfo convergeBalanceAttempt(Payment payment) {
        PaymentAttempt latest = attemptRepository.findLatestForUpdate(payment.getId()).orElse(null);
        if (latest == null || latest.getStatus() != AttemptStatus.UNKNOWN
                || !PROVIDER_TYPE_ACCOUNT.equals(latest.getProviderType())) {
            return null;
        }
        long tenantId = payment.getTenantId();
        String requestNo = latest.getRequestNo();
        String businessNo = payment.getPaymentNo() + "#" + latest.getAttemptNo();
        Long accountId = parseAccountId(latest.getProviderAccountRef());
        log.info("[PAY][REPAY] 余额通道收敛上一 attempt paymentNo={} attemptNo={} requestNo={} accountId={}",
                payment.getPaymentNo(), latest.getAttemptNo(), requestNo, accountId);

        // ① 核销已成功：资金已扣减，查询确认成功
        FundOperationRpcResult capture = accountFundGateway.queryOperation(OP_CAPTURE,
                requestNo + CAPTURE_SUFFIX, tenantId, accountId);
        if (OP_STATUS_SUCCESS.equals(capture.getStatus())) {
            return selfProvider.getObject().confirmExecuteTx(latest.getId(), tenantId,
                    confirmedResult(requestNo + CAPTURE_SUFFIX, latest.getProviderAccountRef(),
                            capture.getResultPayload()));
        }

        // ② 冻结在途：先解冻再新建
        FundOperationRpcResult freeze = accountFundGateway.queryOperation(OP_FREEZE, requestNo,
                tenantId, accountId);
        if (OP_STATUS_SUCCESS.equals(freeze.getStatus()) && accountId != null) {
            FundRpcResult release = accountFundGateway.releaseFreeze(requestNo + RELEASE_SUFFIX,
                    tenantId, accountId, BUSINESS_TYPE_PAYMENT, businessNo);
            if (!release.isSuccess()) {
                // 解冻未确认：复核核销（可能已并发核销），仍未确认则拒绝本次重新支付
                FundOperationRpcResult recheck = accountFundGateway.queryOperation(OP_CAPTURE,
                        requestNo + CAPTURE_SUFFIX, tenantId, accountId);
                if (!OP_STATUS_SUCCESS.equals(recheck.getStatus())) {
                    throw new PayBusinessException(PayErrorCode.PAY_ATTEMPT_STATUS_INVALID,
                            Map.of("paymentNo", payment.getPaymentNo(),
                                    "attemptNo", latest.getAttemptNo(),
                                    "rule", "release not confirmed, retry later"));
                }
                return selfProvider.getObject().confirmExecuteTx(latest.getId(), tenantId,
                        confirmedResult(requestNo + CAPTURE_SUFFIX, latest.getProviderAccountRef(),
                                recheck.getResultPayload()));
            }
            log.info("[PAY][REPAY] 上一 attempt 在途冻结已解冻 paymentNo={} attemptNo={}",
                    payment.getPaymentNo(), latest.getAttemptNo());
        }
        // 冻结未成功（不存在 / 失败 / 处理中）或解冻完成：直接新建
        return null;
    }

    private ProviderExecuteResult confirmedResult(String captureRequestNo, String providerAccountRef,
                                                  String rawResponse) {
        ProviderExecuteResult confirmed = ProviderExecuteResult.success(captureRequestNo, rawResponse);
        confirmed.setProviderAccountRef(providerAccountRef);
        return confirmed;
    }

    private Long parseAccountId(String providerAccountRef) {
        if (!hasText(providerAccountRef)) {
            return null;
        }
        try {
            return Long.valueOf(providerAccountRef.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private ProviderExecuteRequest buildGatewayRequest(PaymentAttempt attempt, Payment payment) {
        ProviderExecuteRequest req = new ProviderExecuteRequest();
        req.setProviderType(attempt.getProviderType());
        req.setRequestNo(attempt.getRequestNo());
        req.setPaymentNo(payment.getPaymentNo());
        req.setTenantId(payment.getTenantId());
        req.setAmount(attempt.getAmount());
        req.setCurrency(payment.getCurrency());
        req.setAttemptNo(attempt.getAttemptNo());
        return req;
    }

    private String buildRequestSnapshot(PaymentAttempt attempt, Payment payment, String paymentMethod) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("paymentNo", payment.getPaymentNo());
        snap.put("orderNo", payment.getOrderNo());
        snap.put("attemptNo", attempt.getAttemptNo());
        snap.put("requestNo", attempt.getRequestNo());
        snap.put("providerType", attempt.getProviderType());
        snap.put("paymentMethod", hasText(paymentMethod) ? paymentMethod : attempt.getProviderType());
        snap.put("amount", attempt.getAmount());
        snap.put("currency", payment.getCurrency());
        return toJson(snap);
    }

    private String buildErrorRaw(Exception e) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("providerType", "STUB");
        snap.put("errorClass", e.getClass().getName());
        snap.put("errorMessage", e.getMessage());
        snap.put("stackTrace", e.getStackTrace().length > 0 ? e.getStackTrace()[0].toString() : null);
        return toJson(snap);
    }

    /**
     * 确定 attempt 序号：显式 attemptNo 或取 pending/processing（取最新一条）。
     */
    private int resolveAttemptNo(long paymentId, long tenantId, String paymentNo, Integer explicitAttemptNo) {
        if (explicitAttemptNo != null && explicitAttemptNo > 0) {
            return explicitAttemptNo;
        }
        // 找 pending/processing：按 attempt_no DESC 取最新一条
        return attemptRepository.findPendingOrProcessingForUpdate(paymentId)
                .map(PaymentAttempt::getAttemptNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NO_PENDING_ATTEMPT,
                        Map.of("paymentNo", paymentNo, "rule", "no pending or processing attempt")));
    }

    private IdempotencyRecord registerGate(long tenantId, String operation, String key, String requestHash) {
        IdempotencyRecord gate = IdempotencyRecord.start(IdWorker.getId(), tenantId, operation, key, requestHash);
        if (idempotencyRepository.insertIfAbsent(gate)) {
            return gate;
        }
        IdempotencyRecord existing = idempotencyRepository.findForUpdate(tenantId, operation, key)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_IN_PROGRESS,
                        Map.of("operation", operation, "key", key)));
        if (!existing.isSameRequest(requestHash)) {
            throw new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_CONFLICT,
                    Map.of("operation", operation, "key", key));
        }
        if (existing.isSuccess()) {
            return null;
        }
        if (existing.getStatus() == IdempotencyStatus.FINAL_FAILURE) {
            throw new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_FAILED,
                    Map.of("operation", operation, "key", key));
        }
        return existing;
    }

    private PaymentAttemptRpcInfo replayAttemptInfo(long tenantId, String key) {
        IdempotencyRecord existing = idempotencyRepository
                .findForUpdate(tenantId, PayOperation.EXECUTE_PAYMENT, key)
                .or(() -> idempotencyRepository.findForUpdate(tenantId, PayOperation.REPAY_PAYMENT, key))
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_IN_PROGRESS,
                        Map.of("key", key)));
        return readJson(existing.getResponseJson(), PaymentAttemptRpcInfo.class);
    }

    /**
     * 支付执行成功 outbox（与 payment/attempt 同一本地事务落库）。
     */
    private void appendPaymentSuccessOutbox(Payment payment, PaymentAttempt attempt) {
        Map<String, Object> payload = buildPaymentResultPayload(payment, attempt);
        outboxRepository.save(OutboxMessage.paymentSuccess(
                OutboxMessage.paymentSuccessEventId(payment.getPaymentNo(), attempt.getAttemptNo()),
                payment.getTenantId(), payment.getId(), payment.getPaymentNo(), toJson(payload)));
    }

    /**
     * 支付执行失败 outbox（Trade 侧仅记日志，本阶段不驱动退款）。
     */
    private void appendPaymentFailedOutbox(Payment payment, PaymentAttempt attempt) {
        Map<String, Object> payload = buildPaymentResultPayload(payment, attempt);
        payload.put("errorCode", attempt.getErrorCode());
        payload.put("errorMessage", attempt.getErrorMessage());
        outboxRepository.save(OutboxMessage.paymentFailed(
                OutboxMessage.paymentFailedEventId(payment.getPaymentNo(), attempt.getAttemptNo()),
                payment.getTenantId(), payment.getId(), payment.getPaymentNo(), toJson(payload)));
    }

    private Map<String, Object> buildPaymentResultPayload(Payment payment, PaymentAttempt attempt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("paymentNo", payment.getPaymentNo());
        payload.put("orderNo", payment.getOrderNo());
        payload.put("tenantId", payment.getTenantId());
        payload.put("orderId", payment.getOrderId());
        payload.put("paymentAttemptNo", attempt.getAttemptNo());
        payload.put("providerType", attempt.getProviderType());
        payload.put("paymentMethod", payment.getPaymentMethod());
        payload.put("providerAccountRef", attempt.getProviderAccountRef());
        payload.put("providerTransactionNo", attempt.getProviderTransactionNo());
        payload.put("attemptStatus", attempt.getStatus().code());
        payload.put("paymentStatus", payment.getStatus().code());
        payload.put("paidAmount", payment.getPaidAmount());
        payload.put("paymentAmount", payment.getAmount());
        payload.put("currency", payment.getCurrency());
        payload.put("paidAtMillis", payment.getPaidAt() == null ? null
                : payment.getPaidAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        payload.put("finishedAtMillis", attempt.getFinishedAt() == null ? null
                : attempt.getFinishedAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        return payload;
    }

    private PaymentAttemptRpcInfo toAttemptRpcInfo(PaymentAttempt attempt, Payment payment) {
        PaymentAttemptRpcInfo info = new PaymentAttemptRpcInfo();
        info.setPaymentNo(attempt.getPaymentNo());
        info.setAttemptNo(attempt.getAttemptNo());
        info.setProviderType(attempt.getProviderType());
        info.setRequestNo(attempt.getRequestNo());
        info.setProviderTransactionNo(attempt.getProviderTransactionNo());
        info.setAmount(attempt.getAmount());
        info.setAttemptStatus(attempt.getStatus() == null ? null : attempt.getStatus().code());
        info.setPaymentStatus(payment.getStatus() == null ? null : payment.getStatus().code());
        info.setFinishedAtMillis(attempt.getFinishedAt() == null ? null
                : attempt.getFinishedAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        info.setErrorCode(attempt.getErrorCode());
        info.setErrorMessage(attempt.getErrorMessage());
        return info;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "serialize failed"));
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
     * 重新支付种子：attempt + 支付单（段① 事务返回，供段② 使用）。
     */
    public record RepaySeeding(PaymentAttempt attempt, Payment payment) {}
}
