package com.kemall.inventory.stock.operation.domain.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.kemall.inventory.stock.operation.domain.exception.OperationBusinessException;
import com.kemall.inventory.stock.operation.domain.exception.OperationErrorCode;
import com.kemall.inventory.stock.operation.domain.model.StockOperation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 幂等领域服务：请求规范化、request_hash 生成、重放 / 冲突判定（纯逻辑，无框架依赖）。
 */
public final class OperationDomainService {

    private static final ObjectMapper NORMALIZER = new ObjectMapper()
            .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true)
            .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);

    private OperationDomainService() {
    }

    /**
     * 请求规范化：将请求对象序列化为 key 有序、无多余空白的 JSON 字符串，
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
     * 生成 request_hash：规范化请求字符串的 SHA-256 小写 hex（64 位）。
     */
    public static String hashRequest(String normalizedRequest) {
        if (normalizedRequest == null) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(normalizedRequest.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
    }

    /**
     * 是否为同请求重放：同幂等键且 request_hash 一致。
     */
    public static boolean isReplay(StockOperation existing, String requestHash) {
        return existing != null
                && existing.getRequestHash() != null
                && existing.getRequestHash().equals(requestHash);
    }

    /**
     * 断言非冲突：同幂等键但 request_hash 不同时抛冲突异常。
     */
    public static void assertNoConflict(StockOperation existing, String requestHash) {
        if (existing != null && !isReplay(existing, requestHash)) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_IDEMPOTENCY_CONFLICT);
        }
    }
}
