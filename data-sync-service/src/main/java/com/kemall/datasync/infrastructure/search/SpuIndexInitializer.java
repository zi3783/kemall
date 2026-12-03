package com.kemall.datasync.infrastructure.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.kemall.datasync.config.ElasticsearchProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringReader;

/**
 * 索引与别名初始化：物理索引 + 读写别名。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SpuIndexInitializer {

    /** 索引结构与 M10 设计一致；IK 分词器由 ES 插件提供。 */
    private static final String MAPPING = """
            {
              "settings": {
                "number_of_shards": 1,
                "number_of_replicas": 0
              },
              "mappings": {
                "properties": {
                  "spuId": {"type": "long"},
                  "tenantId": {"type": "long"},
                  "shopId": {"type": "long"},
                  "spuCode": {"type": "keyword"},
                  "spuName": {
                    "type": "text",
                    "analyzer": "ik_max_word",
                    "search_analyzer": "ik_smart",
                    "fields": {
                      "keyword": {"type": "keyword", "ignore_above": 256}
                    }
                  },
                  "subtitle": {"type": "text", "analyzer": "ik_max_word", "search_analyzer": "ik_smart"},
                  "brandId": {"type": "long"},
                  "brandName": {"type": "keyword"},
                  "categoryIds": {"type": "long"},
                  "mainImage": {"type": "keyword", "index": false},
                  "images": {"type": "keyword", "index": false},
                  "minPrice": {"type": "long"},
                  "maxPrice": {"type": "long"},
                  "skuCount": {"type": "integer"},
                  "status": {"type": "integer"},
                  "publishedAt": {"type": "date"},
                  "attributes": {
                    "type": "nested",
                    "properties": {
                      "attributeId": {"type": "long"},
                      "attributeName": {"type": "keyword"},
                      "valueText": {"type": "text", "analyzer": "ik_max_word"},
                      "valueKeyword": {"type": "keyword", "ignore_above": 256}
                    }
                  },
                  "specs": {
                    "type": "nested",
                    "properties": {
                      "specId": {"type": "long"},
                      "specName": {"type": "keyword"},
                      "valueId": {"type": "long"},
                      "valueName": {"type": "keyword"}
                    }
                  },
                  "syncVersion": {"type": "long"},
                  "suggest": {
                    "type": "completion",
                    "analyzer": "ik_max_word",
                    "search_analyzer": "ik_smart",
                    "contexts": [
                      {"name": "shopId", "type": "category"},
                      {"name": "tenantId", "type": "category"},
                      {"name": "categoryId", "type": "category"}
                    ]
                  }
                }
              }
            }
            """;

    private final ElasticsearchClient client;

    private final ElasticsearchProperties properties;

    @EventListener(ApplicationReadyEvent.class)
    public void ensureIndex() {
        try {
            if (!client.indices().exists(e -> e.index(properties.getIndex())).value()) {
                createIndex(properties.getIndex());
                log.info("[SYNC] 创建索引 {} 完成", properties.getIndex());
            }
            if (!client.indices().existsAlias(a -> a.name(properties.getAlias())).value()) {
                client.indices().updateAliases(u -> u.actions(a -> a.add(add -> add
                        .index(properties.getIndex())
                        .alias(properties.getAlias()))));
                log.info("[SYNC] 创建别名 {} -> {} 完成", properties.getAlias(), properties.getIndex());
            }
        } catch (Exception e) {
            log.error("[SYNC] 索引初始化失败 index={} alias={}", properties.getIndex(), properties.getAlias(), e);
        }
    }

    /** 创建物理索引（全量重建时复用）。 */
    public void createIndex(String index) throws IOException {
        client.indices().create(c -> c.index(index).withJson(new StringReader(MAPPING)));
    }
}
