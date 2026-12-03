package com.kemall.search.application.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.SortOptions;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.json.JsonData;
import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.search.api.dto.SearchProductItem;
import com.kemall.search.config.ElasticsearchProperties;
import com.kemall.search.domain.model.SpuDocument;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/**
 * 消费者商品搜索。
 */
@Service
@RequiredArgsConstructor
public class ProductSearchService {

    private static final int STATUS_ON_SHELF = 1;

    private final ElasticsearchClient elasticsearchClient;

    private final ElasticsearchProperties properties;

    public PageResult<SearchProductItem> search(String keyword, long tenantId, long shopId,
                                                Long categoryId, Long brandId,
                                                Long minPrice, Long maxPrice,
                                                String sortBy, String sortDir,
                                                int page, int size) {
        if (minPrice != null && maxPrice != null && minPrice > maxPrice) {
            throw new IllegalArgumentException("minPrice 不能大于 maxPrice");
        }
        PageQuery query = PageQuery.of(page, size);
        SortOrder order = "asc".equalsIgnoreCase(sortDir) ? SortOrder.Asc : SortOrder.Desc;
        List<SortOptions> sorts = buildSorts(sortBy, order);

        SearchResponse<SpuDocument> response;
        try {
            response = elasticsearchClient.search(request -> {
                request.index(properties.getAlias())
                        .from((int) query.offset())
                        .size((int) query.size())
                        .query(q -> q.bool(b -> {
                            b.filter(f -> f.term(t -> t.field("status").value(STATUS_ON_SHELF)));
                            b.filter(f -> f.term(t -> t.field("tenantId").value(tenantId)));
                            b.filter(f -> f.term(t -> t.field("shopId").value(shopId)));
                            if (categoryId != null) {
                                b.filter(f -> f.term(t -> t.field("categoryIds").value(categoryId)));
                            }
                            if (brandId != null) {
                                b.filter(f -> f.term(t -> t.field("brandId").value(brandId)));
                            }
                            if (minPrice != null || maxPrice != null) {
                                b.filter(f -> f.range(r -> {
                                    r.field("minPrice");
                                    if (minPrice != null) {
                                        r.gte(JsonData.of(minPrice));
                                    }
                                    if (maxPrice != null) {
                                        r.lte(JsonData.of(maxPrice));
                                    }
                                    return r;
                                }));
                            }
                            if (StringUtils.hasText(keyword)) {
                                b.must(m -> m.multiMatch(mm -> mm
                                        .query(keyword.trim())
                                        .fields("spuName^3", "subtitle", "brandName")));
                            }
                            return b;
                        }));
                if (!sorts.isEmpty()) {
                    request.sort(sorts);
                }
                return request;
            }, SpuDocument.class);
        } catch (IOException e) {
            throw new IllegalStateException("商品搜索失败", e);
        }

        long total = response.hits().total() == null ? 0L : response.hits().total().value();
        List<SearchProductItem> items = response.hits().hits().stream()
                .map(hit -> hit.source())
                .filter(Objects::nonNull)
                .map(this::toItem)
                .toList();
        return PageResult.of(items, total, query.page(), query.size());
    }

    private List<SortOptions> buildSorts(String sortBy, SortOrder order) {
        if (!StringUtils.hasText(sortBy) || "relevance".equalsIgnoreCase(sortBy)) {
            return List.of();
        }
        return switch (sortBy) {
            case "price" -> List.of(SortOptions.of(sort -> sort.field(field -> field.field("minPrice").order(order))));
            case "publishedAt" -> List.of(SortOptions.of(sort -> sort.field(field -> field.field("publishedAt").order(order))));
            default -> throw new IllegalArgumentException("不支持的排序字段: " + sortBy);
        };
    }

    private SearchProductItem toItem(SpuDocument document) {
        return SearchProductItem.builder()
                .spuId(document.getSpuId())
                .spuName(document.getSpuName())
                .subtitle(document.getSubtitle())
                .brandId(document.getBrandId())
                .brandName(document.getBrandName())
                .mainImage(document.getMainImage())
                .minPrice(document.getMinPrice())
                .maxPrice(document.getMaxPrice())
                .skuCount(document.getSkuCount())
                .categoryIds(document.getCategoryIds())
                .publishedAt(document.getPublishedAt())
                .build();
    }
}
