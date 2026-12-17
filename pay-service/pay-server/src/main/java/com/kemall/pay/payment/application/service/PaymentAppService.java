package com.kemall.pay.payment.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.pay.api.rpc.dto.CreatePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.PayCloseRpcResult;
import com.kemall.pay.api.rpc.dto.PaymentRpcInfo;
import com.kemall.pay.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.pay.outbox.domain.model.OutboxMessage;
import com.kemall.pay.outbox.domain.repository.OutboxRepository;
import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;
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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 支付单应用服务：创建支付单 + 关闭支付单 + 查询。
 *
 * <p><b>创建/关单竞态的收敛（不依赖任何时间窗口）</b>：两条路径在同一订单上使用
 * 一致的加锁顺序 {@code CREATE 门闩 → CLOSE 门闩 → payment 行}：</p>
 * <pre>
 * 创建：INSERT idempotency_record(CREATE_PAYMENT, orderNo)
 *       → SELECT ... FOR UPDATE idempotency_record(CLOSE_PAYMENT, orderNo)   （锁定读，读最新已提交）
 *       → SELECT ... FOR UPDATE payment(tenant_id, order_id)                （uk_tenant_order）
 *       → INSERT payment / payment_attempt / PAYMENT_CREATED outbox
 * 关单：INSERT idempotency_record(CLOSE_PAYMENT, orderNo)
 *       → SELECT ... FOR UPDATE payment(tenant_id, order_id)
 *       → 关闭（或返回 REGISTERED 告知「创建路径会读到本次登记」）
 * </pre>
 * <p>关单登记在唯一索引上的插入会与创建路径的锁定读互相阻塞，
 * 因此「关单先到 → 创建即关闭」「创建先到 → 关单按行锁关闭」两个分支由数据库
 * 唯一索引 + 行锁唯一确定，不存在事件先后概率问题；加锁顺序一致也不产生死锁。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentAppService {

    /** 幂等记录资源类型 */
    private static final String RESOURCE_PAYMENT = "PAYMENT";

    /** 本阶段仅首笔支付：重新支付复用支付单并新增 attempt（后续阶段实现） */
    private static final int FIRST_ATTEMPT_NO = 1;

    private final PaymentRepository paymentRepository;

    private final PaymentAttemptRepository attemptRepository;

    private final IdempotencyRepository idempotencyRepository;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final ObjectMapper objectMapper;

    // ------------------------------------------------------------------
    // 创建支付单
    // ------------------------------------------------------------------

    /**
     * 创建支付单（幂等）。
     *
     * <p>幂等键 = 订单号（同订单只会创建一个支付单）；若关单意图已先行登记，
     * 支付单直接创建为「4已关闭」并投递 status=4 的 {@code PAYMENT_CREATED} 事件。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public PaymentRpcInfo createPayment(String idempotencyKey, CreatePaymentRpcRequest request) {
        validate(request);
        long tenantId = request.getTenantId();
        long orderId = request.getOrderId();
        String orderNo = request.getOrderNo();
        String key = hasText(idempotencyKey) ? idempotencyKey : orderNo;
        String requestHash = IdempotencyDomainService.hashRequest(orderNo,
                String.valueOf(request.getPaymentAmount()), String.valueOf(request.getCurrency()));

        IdempotencyRecord gate = registerGate(tenantId, PayOperation.CREATE_PAYMENT, key, requestHash);
        if (gate == null) {
            return replayPaymentInfo(tenantId, PayOperation.CREATE_PAYMENT, key);
        }

        // 段②：关单意图锁定读（读最新已提交；与关单路径的登记插入在唯一索引上互斥）
        boolean closeRegistered = idempotencyRepository
                .findForUpdate(tenantId, PayOperation.CLOSE_PAYMENT, orderNo).isPresent();

        // 段③：支付单（uk_tenant_order 唯一键兜底不同幂等键的并发创建）
        Payment payment = paymentRepository.findByOrderForUpdate(tenantId, orderId).orElse(null);
        boolean created = false;
        if (payment == null) {
            Payment candidate = Payment.create(IdWorker.getId(), tenantId, orderId, orderNo,
                    request.getCurrency(), request.getPaymentAmount(), paymentNoOf(),
                    PaymentStatus.UNPAID, null);
            if (closeRegistered) {
                candidate.closeByPreRegisteredIntent();
            }
            try {
                paymentRepository.save(candidate);
                payment = candidate;
                created = true;
            } catch (DuplicateKeyException e) {
                payment = paymentRepository.findByOrderForUpdate(tenantId, orderId)
                        .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                                Map.of("orderNo", orderNo, "rule", "payment insert conflict but row missing")));
            }
        } else if (closeRegistered && payment.isClosable()) {
            // 支付单已存在但关单意图先登记：按意图关闭（重复调用幂等）
            payment.closeByPreRegisteredIntent();
            paymentRepository.update(payment);
        }

        if (created) {
            PaymentAttempt attempt = PaymentAttempt.pending(IdWorker.getId(), tenantId, payment.getId(),
                    payment.getPaymentNo(), FIRST_ATTEMPT_NO, payment.getAmount());
            attemptRepository.save(attempt);
            appendPaymentCreatedOutbox(payment, attempt);
        }

        PaymentRpcInfo info = toRpcInfo(payment);
        gate.markSuccess(toJson(info), RESOURCE_PAYMENT, payment.getPaymentNo());
        idempotencyRepository.update(gate);
        log.info("[PAY][CREATE] 支付单就绪 paymentNo={} orderNo={} status={} created={} closeRegistered={}",
                payment.getPaymentNo(), orderNo, payment.getStatus().code(), created, closeRegistered);
        // 事务提交后立即投递 PAYMENT_CREATED（created=true 时才写了 outbox），
        // 交易侧占位记录（8 支付单创建中）随之毫秒级终结；失败由 30 秒扫描兜底
        if (created) {
            outboxImmediateTrigger.trigger();
        }
        return info;
    }

    // ------------------------------------------------------------------
    // 关闭支付单
    // ------------------------------------------------------------------

    /**
     * 按支付单号关闭（幂等）：用于支付单已存在时的未支付取消/超时关闭。
     */
    @Transactional(rollbackFor = Exception.class)
    public PaymentRpcInfo closePayment(String idempotencyKey, String paymentNo, Integer reasonType) {
        if (!hasText(paymentNo)) {
            throw new PayBusinessException(PayErrorCode.PAY_NOT_FOUND, Map.of("rule", "paymentNo required"));
        }
        // 非锁定读仅用于取租户上下文（不产生行锁，不影响加锁顺序）
        Payment snapshot = paymentRepository.findByPaymentNo(paymentNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", paymentNo)));
        String key = hasText(idempotencyKey) ? idempotencyKey : paymentNo;
        String requestHash = IdempotencyDomainService.hashRequest("CLOSE_PAYMENT", paymentNo);
        IdempotencyRecord gate = registerGate(snapshot.getTenantId(), PayOperation.CLOSE_PAYMENT, key,
                requestHash);
        if (gate == null) {
            return replayPaymentInfo(snapshot.getTenantId(), PayOperation.CLOSE_PAYMENT, key);
        }

        Payment payment = paymentRepository.findByPaymentNoForUpdate(paymentNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", paymentNo)));
        payment.close(reasonType);
        paymentRepository.update(payment);

        PaymentRpcInfo info = toRpcInfo(payment);
        gate.markSuccess(toJson(info), RESOURCE_PAYMENT, payment.getPaymentNo());
        idempotencyRepository.update(gate);
        log.info("[PAY][CLOSE] 支付单关闭 paymentNo={} status={} reasonType={}",
                paymentNo, payment.getStatus().code(), reasonType);
        return info;
    }

    /**
     * 按订单号关闭（幂等）：支付单可能尚未创建时使用，与创建路径共用订单号作为幂等身份。
     */
    @Transactional(rollbackFor = Exception.class)
    public PayCloseRpcResult closePaymentByOrder(long tenantId, long orderId, String orderNo,
                                                 Integer reasonType) {
        if (tenantId <= 0 || orderId <= 0 || !hasText(orderNo)) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("orderNo", String.valueOf(orderNo)));
        }
        String requestHash = IdempotencyDomainService.hashRequest("CLOSE_BY_ORDER", orderNo);
        IdempotencyRecord gate = registerGate(tenantId, PayOperation.CLOSE_PAYMENT, orderNo, requestHash);
        if (gate == null) {
            return replayCloseResult(tenantId, orderNo);
        }

        Payment payment = paymentRepository.findByOrderForUpdate(tenantId, orderId).orElse(null);
        PayCloseRpcResult result = new PayCloseRpcResult();
        if (payment == null) {
            result.setOutcome(PayCloseRpcResult.OUTCOME_REGISTERED);
        } else {
            payment.close(reasonType);
            paymentRepository.update(payment);
            result.setOutcome(PayCloseRpcResult.OUTCOME_CLOSED);
            result.setPaymentNo(payment.getPaymentNo());
            result.setPaymentStatus(payment.getStatus().code());
        }
        gate.markSuccess(toJson(result), RESOURCE_PAYMENT,
                payment == null ? orderNo : payment.getPaymentNo());
        idempotencyRepository.update(gate);
        log.info("[PAY][CLOSE] 按订单关闭 orderNo={} outcome={} paymentNo={}",
                orderNo, result.getOutcome(), result.getPaymentNo());
        return result;
    }

    /**
     * 按支付单号查询（RPC 结果未知时同身份重放）。
     */
    public PaymentRpcInfo queryPayment(String paymentNo) {
        return paymentRepository.findByPaymentNo(paymentNo)
                .map(this::toRpcInfo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_NOT_FOUND,
                        Map.of("paymentNo", String.valueOf(paymentNo))));
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /**
     * 幂等门闩登记：首次登记返回新记录；同身份已登记时按状态决定重放或继续。
     *
     * @return 需要继续执行时返回记录；命中成功重放时返回 null（调用方直接读 response_json 重放）
     */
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
        // 处理中：本服务单事务内不会留下该状态，按幂等语义继续推进
        return existing;
    }

    private PaymentRpcInfo replayPaymentInfo(long tenantId, String operation, String key) {
        IdempotencyRecord existing = idempotencyRepository.findForUpdate(tenantId, operation, key)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_IN_PROGRESS,
                        Map.of("operation", operation, "key", key)));
        return readJson(existing.getResponseJson(), PaymentRpcInfo.class);
    }

    private PayCloseRpcResult replayCloseResult(long tenantId, String orderNo) {
        IdempotencyRecord existing = idempotencyRepository
                .findForUpdate(tenantId, PayOperation.CLOSE_PAYMENT, orderNo)
                .orElseThrow(() -> new PayBusinessException(PayErrorCode.PAY_IDEMPOTENCY_IN_PROGRESS,
                        Map.of("operation", PayOperation.CLOSE_PAYMENT, "key", orderNo)));
        return readJson(existing.getResponseJson(), PayCloseRpcResult.class);
    }

    /**
     * 支付单创建完成事件（与支付单/尝试同一本地事务落 outbox）。
     */
    private void appendPaymentCreatedOutbox(Payment payment, PaymentAttempt attempt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("paymentNo", payment.getPaymentNo());
        payload.put("orderNo", payment.getOrderNo());
        payload.put("tenantId", payment.getTenantId());
        payload.put("orderId", payment.getOrderId());
        payload.put("paymentAttemptNo", attempt.getAttemptNo());
        payload.put("paymentStatus", payment.getStatus().code());
        payload.put("paymentAmount", payment.getAmount());
        payload.put("paidAmount", payment.getPaidAmount());
        payload.put("currency", payment.getCurrency());
        payload.put("paidAtMillis", payment.getPaidAt() == null ? null
                : payment.getPaidAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        outboxRepository.save(OutboxMessage.paymentCreated(
                OutboxMessage.paymentCreatedEventId(payment.getPaymentNo()),
                payment.getTenantId(), payment.getId(), payment.getPaymentNo(), toJson(payload)));
    }

    private static void validate(CreatePaymentRpcRequest request) {
        if (request == null) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED, Map.of("rule", "request required"));
        }
        if (request.getTenantId() == null || request.getTenantId() <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED, Map.of("rule", "tenantId required"));
        }
        if (request.getOrderId() == null || request.getOrderId() <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED, Map.of("rule", "orderId required"));
        }
        if (request.getOrderNo() == null || request.getOrderNo().isBlank()) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED, Map.of("rule", "orderNo required"));
        }
        if (request.getPaymentAmount() == null || request.getPaymentAmount() <= 0) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID,
                    Map.of("paymentAmount", String.valueOf(request.getPaymentAmount())));
        }
        if (request.getCurrency() == null || request.getCurrency().isBlank()) {
            throw new PayBusinessException(PayErrorCode.PAY_AMOUNT_INVALID, Map.of("rule", "currency required"));
        }
    }

    /**
     * Pay 支付单号：PAY + 雪花 ID。
     */
    private static String paymentNoOf() {
        return "PAY" + IdWorker.getId();
    }

    private PaymentRpcInfo toRpcInfo(Payment payment) {
        PaymentRpcInfo info = new PaymentRpcInfo();
        info.setPaymentNo(payment.getPaymentNo());
        info.setOrderNo(payment.getOrderNo());
        info.setPaymentAmount(payment.getAmount());
        info.setPaidAmount(payment.getPaidAmount());
        info.setRefundingAmount(payment.getRefundingAmount());
        info.setRefundedAmount(payment.getRefundedAmount());
        info.setPaymentStatus(payment.getStatus() == null ? null : payment.getStatus().code());
        info.setPaidAtMillis(payment.getPaidAt() == null ? null
                : payment.getPaidAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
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
}
