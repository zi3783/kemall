package com.kemall.search.application.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.CompletionContext;
import co.elastic.clients.elasticsearch.core.search.CompletionSuggestOption;
import co.elastic.clients.elasticsearch.core.search.Suggestion;
import com.kemall.search.api.dto.SuggestItem;
import com.kemall.search.config.ElasticsearchProperties;
import com.kemall.search.domain.model.SpuDocument;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 搜索补全（completion suggester）。
 */
@Service
@RequiredArgsConstructor
public class SuggestService {

    private static final String SUGGEST_NAME = "spu-suggest";

    private static final int SUGGEST_SIZE = 10;

    private final ElasticsearchClient elasticsearchClient;

    private final ElasticsearchProperties properties;

    public List<SuggestItem> suggest(String prefix, long shopId, Long tenantId) {
        if (!StringUtils.hasText(prefix)) {
            throw new IllegalArgumentException("prefix 不能为空");
        }
        Map<String, List<CompletionContext>> contexts = new HashMap<>();
        contexts.put("shopId", List.of(categoryContext(shopId)));
        if (tenantId != null) {
            contexts.put("tenantId", List.of(categoryContext(tenantId)));
        }
        try {
            SearchResponse<SpuDocument> response = elasticsearchClient.search(request -> request
                            .index(properties.getAlias())
                            .suggest(suggest -> suggest.suggesters(SUGGEST_NAME, suggestion -> suggestion
                                    .prefix(prefix.trim())
                                    .completion(completion -> completion
                                            .field("suggest")
                                            .size(SUGGEST_SIZE)
                                            .skipDuplicates(true)
                                            .contexts(contexts)))),
                    SpuDocument.class);
            return extract(response);
        } catch (IOException e) {
            throw new IllegalStateException("搜索补全失败", e);
        }
    }

    private CompletionContext categoryContext(long value) {
        return CompletionContext.of(context -> context.context(ctx -> ctx.category(String.valueOf(value))));
    }

    private List<SuggestItem> extract(SearchResponse<SpuDocument> response) {        List<SuggestItem> items = new ArrayList<>();
        for (Suggestion<SpuDocument> suggestion : response.suggest().getOrDefault(SUGGEST_NAME, List.of())) {
            if (!suggestion.isCompletion()) {
                continue;
            }
            for (CompletionSuggestOption<SpuDocument> option : suggestion.completion().options()) {
                SpuDocument source = option.source();
                items.add(SuggestItem.builder()
                        .text(option.text())
                        .spuId(source == null ? null : source.getSpuId())
                        .build());
            }
        }
        return items;
    }
}
