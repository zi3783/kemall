package com.kemall.search.config;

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

    private List<String> uris = new ArrayList<>();

    private String alias = "kemall_spu";
}
