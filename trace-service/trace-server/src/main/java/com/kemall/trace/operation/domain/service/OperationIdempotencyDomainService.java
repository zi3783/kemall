package com.kemall.trace.operation.domain.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.kemall.common.contract.util.Digests;
import com.kemall.trace.operation.domain.exception.OperationBusinessException;
import com.kemall.trace.operation.domain.exception.OperationErrorCode;
import com.kemall.trace.operation.domain.model.OperationStatus;
import com.kemall.trace.operation.domain.model.OrderOperation;
import com.kemall.trace.operation.domain.model.ReplayDecision;

import java.util.Map;

/**
 * 订单操作幂等规则（纯领域逻辑，无框架/持久化依赖）。
 *
 * <p>规则（DDL 实现约束 5 的领域表达）：</p>
 * <ul>
 *   <li>幂等身份 = (tenant_id, operation_type, idempotency_key)，唯一键兜底；</li>
 *   <li>同幂等键请求先做规范化（key 有序 JSON）并计算 request_hash（SHA-256）；
 *       同键不同 hash 视为异参冲突，直接拒绝（45042）；</li>
 *   <li>同键同 hash 重放按既有操作状态裁决：
 *       已成功 → 返回既有结果；业务拒绝 → 原样拒绝；需人工 → 提示人工；
 *       处理中/可重试失败 → 以同一身份继续执行（禁止新建副作用）。</li>
 * </ul>
 */
public final class OperationIdempotencyDomainService {

    private static final ObjectMapper NORMALIZER = new ObjectMapper()
            .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true)
            .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);

    private OperationIdempotencyDomainService() {
    }

    /**
     * 请求规范化：序列化为 key 有序、无多余空白的 JSON 字符串，
     * 保证语义相同的请求产生一致的哈希。
     */
    public static String normalizeRequest(Object request) {
        if (request == null) {
            return "null";
        }
        try {
            return NORMALIZER.writeValueAsString(request);
        } catch (JsonProcessingException e) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
    }

    /**
     * 生成 request_hash：规范化请求字符串的 SHA-256 小写 hex（64 位），
     * 复用 common-contract 的 {@link Digests}。
     */
    public static String hashRequest(String normalizedRequest) {
        if (normalizedRequest == null) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
        return Digests.sha256Hex(normalizedRequest);
    }

    /**
     * 是否为同请求重放：同幂等键且 request_hash 一致。
     */
    public static boolean isReplay(OrderOperation existing, String requestHash) {
        return existing != null
                && existing.getRequestHash() != null
                && existing.getRequestHash().equals(requestHash);
    }

    /**
     * 断言非冲突：同幂等键但 request_hash 不同时抛 45042。
     */
    public static void assertNoConflict(OrderOperation existing, String requestHash) {
        if (existing != null && !isReplay(existing, requestHash)) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_IDEMPOTENCY_CONFLICT,
                    Map.of("operationNo", String.valueOf(existing.getOperationNo())));
        }
    }

    /**
     * 幂等重放裁决：按既有操作状态输出 {@link ReplayDecision}。
     *
     * <p>调用方（应用层）依据裁决结果：EXECUTE_NEW 创建操作记录并执行；
     * RETRY_EXECUTION 以同一身份继续执行；其余按既有结果返回或抛出。</p>
     */
    public static ReplayDecision decideReplay(OrderOperation existing, String requestHash) {
        if (existing == null) {
            return ReplayDecision.EXECUTE_NEW;
        }
        assertNoConflict(existing, requestHash);
        OperationStatus status = existing.getOperationStatus();
        if (status == null) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_STATUS_INVALID);
        }
        return switch (status) {
            case SUCCESS -> ReplayDecision.RETURN_SUCCESS_RESULT;
            case BUSINESS_REJECTED -> ReplayDecision.THROW_RECORDED_REJECTION;
            case MANUAL_REQUIRED -> ReplayDecision.THROW_MANUAL_REQUIRED;
            case PROCESSING, RETRYABLE_FAILURE -> ReplayDecision.RETRY_EXECUTION;
        };
    }
}
