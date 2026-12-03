package com.kemall.datasync.application;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.VersionType;
import com.kemall.datasync.config.ElasticsearchProperties;
import com.kemall.datasync.domain.model.SpuSearchDocument;
import com.kemall.datasync.domain.model.SyncRows;
import com.kemall.datasync.infrastructure.persistence.mapper.ProductSyncSourceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;

/**
 * SPU 同步：读取最新版本号 → 组装文档 → external_gte 写入 ES。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpuSyncService {

    private final ProductSyncSourceMapper sourceMapper;

    private final SpuDocumentAssembler documentAssembler;

    private final ElasticsearchClient elasticsearchClient;

    private final ElasticsearchProperties properties;

    /**
     * 同步单个 SPU。事务读保证版本号与业务数据来自同一快照。
     */
    @Transactional(readOnly = true)
    public void sync(long spuId) throws IOException {
        SyncRows.SyncVersion version = sourceMapper.selectVersion(spuId);
        if (version == null) {
            log.warn("[SYNC] spuId={} 无同步版本记录，跳过", spuId);
            return;
        }
        SpuSearchDocument document = documentAssembler.assemble(version);
        elasticsearchClient.index(index -> index
                .index(properties.getAlias())
                .id(String.valueOf(spuId))
                .document(document)
                .version(document.getSyncVersion())
                .versionType(VersionType.ExternalGte));
        log.info("[SYNC] 同步完成 spuId={} version={} status={}",
                spuId, document.getSyncVersion(), document.getStatus());
    }
}
