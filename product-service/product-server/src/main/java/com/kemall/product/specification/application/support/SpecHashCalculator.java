package com.kemall.product.specification.application.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.util.Digests;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.TreeMap;

/**
 * 规格组合规范化与哈希计算。
 *
 * <p>规范化：按规格编码字典序排序后序列化为紧凑 JSON；
 * 哈希：规范化 JSON 的 SHA-256 十六进制小写摘要。无规格商品使用 {} 及其哈希。</p>
 */
@Component
@RequiredArgsConstructor
public class SpecHashCalculator {

    public static final String EMPTY_SPEC_JSON = "{}";

    private final ObjectMapper objectMapper;

    /** 生成规范化 JSON（键按规格编码升序）。 */
    public String canonicalJson(Map<String, String> specJson) {
        TreeMap<String, String> sorted = new TreeMap<>(specJson);
        try {
            return objectMapper.writeValueAsString(sorted);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("规格组合序列化失败", e);
        }
    }

    /** 计算 JSON 的 SHA-256 摘要。 */
    public String hash(String json) {
        return Digests.sha256Hex(json);
    }

    /** 空规格的哈希。 */
    public String emptyHash() {
        return hash(EMPTY_SPEC_JSON);
    }
}
