package com.kemall.datasync.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.ElasticsearchTransport;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.URI;
import java.util.List;

/**
 * Elasticsearch Java Client 装配。
 */
@Configuration
public class ElasticsearchConfig {

    @Bean
    public ElasticsearchClient elasticsearchClient(ElasticsearchProperties properties) {
        List<HttpHost> hosts = properties.getUris().stream()
                .map(URI::create)
                .map(uri -> new HttpHost(uri.getHost(), uri.getPort() <= 0 ? 9200 : uri.getPort(), uri.getScheme()))
                .toList();
        RestClient restClient = RestClient.builder(hosts.toArray(new HttpHost[0])).build();
        ElasticsearchTransport transport = new RestClientTransport(restClient, new JacksonJsonpMapper());
        return new ElasticsearchClient(transport);
    }
}
