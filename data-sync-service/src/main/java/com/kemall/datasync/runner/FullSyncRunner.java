package com.kemall.datasync.runner;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import co.elastic.clients.elasticsearch.indices.update_aliases.Action;
import com.kemall.datasync.application.SpuDocumentAssembler;
import com.kemall.datasync.config.ElasticsearchProperties;
import com.kemall.datasync.domain.model.SpuSearchDocument;
import com.kemall.datasync.domain.model.SyncRows;
import com.kemall.datasync.infrastructure.persistence.mapper.ProductSyncSourceMapper;
import com.kemall.datasync.infrastructure.search.SpuIndexInitializer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 全量重建（手动开关，默认关闭）：建 v{N+1} → 灌数 → 原子切别名 → 删除旧索引。
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "kemall.sync.full-sync", name = "enabled", havingValue = "true")
public class FullSyncRunner implements ApplicationRunner {

    private static final int PAGE_SIZE = 500;

    private static final Pattern INDEX_VERSION = Pattern.compile("_v(\\d+)$");

    private final ProductSyncSourceMapper sourceMapper;

    private final SpuDocumentAssembler documentAssembler;

    private final SpuIndexInitializer indexInitializer;

    private final ElasticsearchClient elasticsearchClient;

    private final ElasticsearchProperties properties;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String alias = properties.getAlias();
        Set<String> oldIndices = resolveAliasIndices(alias);
        int currentVersion = oldIndices.stream()
                .map(this::parseIndexVersion)
                .filter(version -> version != null)
                .max(Integer::compareTo)
                .orElse(0);
        String base = properties.getIndex().replaceAll("_v\\d+$", "");
        String newIndex = base + "_v" + (currentVersion + 1);

        log.warn("[SYNC-FULL] 开始全量重建 alias={} oldIndices={} newIndex={}", alias, oldIndices, newIndex);
        indexInitializer.createIndex(newIndex);

        long cursor = 0L;
        long total = 0L;
        while (true) {
            List<SyncRows.SyncVersion> batch = sourceMapper.selectVersionsAfter(cursor, PAGE_SIZE);
            if (batch.isEmpty()) {
                break;
            }
            cursor = batch.get(batch.size() - 1).getSpuId();
            List<BulkOperation> operations = new ArrayList<>(batch.size());
            for (SyncRows.SyncVersion row : batch) {
                SpuSearchDocument document = documentAssembler.assemble(row);
                operations.add(BulkOperation.of(op -> op.index(index -> index
                        .index(newIndex)
                        .id(String.valueOf(document.getSpuId()))
                        .document(document))));
            }
            BulkResponse response = elasticsearchClient.bulk(BulkRequest.of(b -> b.operations(operations)));
            if (response.errors()) {
                throw new IllegalStateException("全量重建写入失败 newIndex=" + newIndex);
            }
            total += batch.size();
            if (batch.size() < PAGE_SIZE) {
                break;
            }
        }

        switchAlias(alias, oldIndices, newIndex);
        log.warn("[SYNC-FULL] 全量重建完成 alias={} newIndex={} total={}", alias, newIndex, total);
        for (String oldIndex : oldIndices) {
            if (!oldIndex.equals(newIndex)) {
                elasticsearchClient.indices().delete(d -> d.index(oldIndex));
                log.warn("[SYNC-FULL] 已删除旧索引 {}", oldIndex);
            }
        }
    }

    private Set<String> resolveAliasIndices(String alias) {
        Set<String> indices = new LinkedHashSet<>();
        try {
            Map<String, ?> aliasResult = elasticsearchClient.indices().getAlias(a -> a.name(alias)).result();
            indices.addAll(aliasResult.keySet());
        } catch (Exception e) {
            log.warn("[SYNC-FULL] 别名 {} 不存在或读取失败，按首次重建处理", alias);
        }
        return indices;
    }

    private void switchAlias(String alias, Set<String> oldIndices, String newIndex) throws Exception {
        List<Action> actions = new ArrayList<>();
        for (String oldIndex : oldIndices) {
            actions.add(Action.of(action -> action.remove(remove -> remove.index(oldIndex).alias(alias))));
        }
        actions.add(Action.of(action -> action.add(add -> add.index(newIndex).alias(alias))));
        elasticsearchClient.indices().updateAliases(u -> u.actions(actions));
        log.warn("[SYNC-FULL] 别名切换完成 {} -> {}", alias, newIndex);
    }

    private Integer parseIndexVersion(String index) {
        Matcher matcher = INDEX_VERSION.matcher(index);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : null;
    }
}
