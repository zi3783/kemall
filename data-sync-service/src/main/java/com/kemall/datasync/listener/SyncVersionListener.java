package com.kemall.datasync.listener;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.datasync.application.SpuSyncService;
import com.kemall.datasync.domain.dto.CanalMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * product_sync_version 的 Canal Kafka 消息监听器。
 *
 * <p>失败时抛出异常，由 {@code DefaultErrorHandler} 本地重试 3 次后投递到死信 Topic。</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SyncVersionListener {

    private static final String SYNC_TABLE = "product_sync_version";

    private final ObjectMapper objectMapper;

    private final SpuSyncService spuSyncService;

    @KafkaListener(
            topics = "${kemall.sync.topic:product_sync_version}",
            groupId = "${kemall.sync.consumer-group:data-sync-service}")
    public void onMessage(String body) {
        CanalMessage canalMessage;
        try {
            canalMessage = objectMapper.readValue(body, CanalMessage.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Canal 消息解析失败", e);
        }
        if (Boolean.TRUE.equals(canalMessage.getIsDdl())) {
            log.warn("[SYNC] 忽略 DDL 消息 table={}", canalMessage.getTableName());
            return;
        }
        if (!SYNC_TABLE.equals(canalMessage.getTableName())) {
            log.debug("[SYNC] 忽略非同步表消息 table={}", canalMessage.getTableName());
            return;
        }
        Set<Long> spuIds = extractSpuIds(canalMessage);
        if (spuIds.isEmpty()) {
            log.warn("[SYNC] 消息中未解析到 spu_id type={} body={}", canalMessage.getType(), body);
            return;
        }
        for (Long spuId : spuIds) {
            try {
                spuSyncService.sync(spuId);
            } catch (IOException e) {
                throw new IllegalStateException("ES 同步失败 spuId=" + spuId, e);
            }
        }
    }

    private Set<Long> extractSpuIds(CanalMessage canalMessage) {
        Set<Long> spuIds = new LinkedHashSet<>();
        collectSpuIds(canalMessage.getData(), spuIds);
        collectSpuIds(canalMessage.getOld(), spuIds);
        return spuIds;
    }

    private void collectSpuIds(List<Map<String, Object>> rows, Set<Long> target) {
        if (rows == null) {
            return;
        }
        for (Map<String, Object> row : rows) {
            Object value = row.get("spu_id");
            if (value == null) {
                value = row.get("spuId");
            }
            Long spuId = toLong(value);
            if (spuId != null) {
                target.add(spuId);
            }
        }
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
