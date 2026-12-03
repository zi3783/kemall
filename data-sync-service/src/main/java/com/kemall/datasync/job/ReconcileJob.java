package com.kemall.datasync.job;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.MgetResponse;
import co.elastic.clients.elasticsearch.core.mget.MultiGetResponseItem;
import com.kemall.datasync.application.SpuSyncService;
import com.kemall.datasync.config.ElasticsearchProperties;
import com.kemall.datasync.domain.model.SpuSearchDocument;
import com.kemall.datasync.domain.model.SyncRows;
import com.kemall.datasync.infrastructure.persistence.mapper.ProductSyncSourceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 每日全量对账：按 spu_id 游标分页比对 ES syncVersion，差集补推。
 *
 * <p>不一致率超过 1% 仅告警，不自动重建索引。</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ReconcileJob {

    private static final int BATCH_SIZE = 1000;

    private static final double MISMATCH_THRESHOLD_PERCENT = 1.0;

    private final ProductSyncSourceMapper sourceMapper;

    private final SpuSyncService spuSyncService;

    private final ElasticsearchClient elasticsearchClient;

    private final ElasticsearchProperties properties;

    @Scheduled(cron = "${kemall.sync.reconcile.cron:0 30 3 * * *}")
    public void reconcile() {
        long cursor = 0L;
        long checked = 0L;
        long mismatched = 0L;
        while (true) {
            List<SyncRows.SyncVersion> batch = sourceMapper.selectVersionsAfter(cursor, BATCH_SIZE);
            if (batch.isEmpty()) {
                break;
            }
            cursor = batch.get(batch.size() - 1).getSpuId();
            checked += batch.size();
            mismatched += reconcileBatch(batch);
            if (batch.size() < BATCH_SIZE) {
                break;
            }
        }
        if (checked == 0) {
            log.info("[SYNC-RECONCILE] 无同步版本数据，跳过");
            return;
        }
        double mismatchRate = mismatched * 100.0 / checked;
        if (mismatchRate > MISMATCH_THRESHOLD_PERCENT) {
            log.error("[SYNC-RECONCILE] 不一致率过高 checked={} mismatched={} rate={}%（阈值 {}%），请人工排查",
                    checked, mismatched, String.format("%.2f", mismatchRate), MISMATCH_THRESHOLD_PERCENT);
        } else {
            log.info("[SYNC-RECONCILE] 对账完成 checked={} mismatched={} rate={}%",
                    checked, mismatched, String.format("%.2f", mismatchRate));
        }
    }

    private long reconcileBatch(List<SyncRows.SyncVersion> batch) {
        List<String> ids = batch.stream().map(row -> String.valueOf(row.getSpuId())).toList();
        Map<String, Long> esVersions = loadEsVersions(ids);
        long mismatched = 0L;
        for (SyncRows.SyncVersion row : batch) {
            Long esVersion = esVersions.get(String.valueOf(row.getSpuId()));
            if (esVersion != null && esVersion.equals(row.getVersion())) {
                continue;
            }
            mismatched++;
            try {
                spuSyncService.sync(row.getSpuId());
            } catch (Exception e) {
                log.error("[SYNC-RECONCILE] 补推失败 spuId={}", row.getSpuId(), e);
            }
        }
        return mismatched;
    }

    private Map<String, Long> loadEsVersions(List<String> ids) {
        Map<String, Long> result = new HashMap<>();
        try {
            MgetResponse<SpuSearchDocument> response = elasticsearchClient.mget(
                    request -> request.index(properties.getAlias()).ids(ids), SpuSearchDocument.class);
            for (MultiGetResponseItem<SpuSearchDocument> item : response.docs()) {
                if (!item.isResult() || !item.result().found() || item.result().source() == null) {
                    continue;
                }
                result.put(item.result().id(), item.result().source().getSyncVersion());
            }
        } catch (Exception e) {
            log.error("[SYNC-RECONCILE] 批量读取 ES 版本失败 size={}", ids.size(), e);
        }
        return result;
    }
}
