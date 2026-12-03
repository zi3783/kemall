package com.kemall.datasync.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Elasticsearch 连接与索引配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "kemall.elasticsearch")
public class ElasticsearchProperties {

    /** ES HTTP 地址列表，如 http://127.0.0.1:9200 */
    private List<String> uris = new ArrayList<>();

    /** 物理索引名 */
    private String index = "kemall_spu_v1";

    /** 读写别名 */
    private String alias = "kemall_spu";
}
