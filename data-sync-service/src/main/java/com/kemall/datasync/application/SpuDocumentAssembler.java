package com.kemall.datasync.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.datasync.domain.model.SpuSearchDocument;
import com.kemall.datasync.domain.model.SyncRows;
import com.kemall.datasync.infrastructure.persistence.mapper.ProductSyncSourceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 同步源 → ES 文档组装。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SpuDocumentAssembler {

    private static final int KEYWORD_MAX_LENGTH = 256;

    private final ProductSyncSourceMapper sourceMapper;

    private final ObjectMapper objectMapper;

    /**
     * 组装文档；SPU 已删除时返回 status=-1 的墓碑文档（不物理删除索引文档）。
     */
    public SpuSearchDocument assemble(SyncRows.SyncVersion version) {
        long spuId = version.getSpuId();
        SpuSearchDocument.SpuSearchDocumentBuilder builder = SpuSearchDocument.builder()
                .spuId(spuId)
                .tenantId(version.getTenantId())
                .shopId(version.getShopId())
                .syncVersion(version.getVersion())
                .categoryIds(List.of())
                .images(List.of())
                .attributes(List.of())
                .specs(List.of());

        SyncRows.SpuBasic spu = sourceMapper.selectSpu(spuId);
        if (spu == null) {
            return builder.status(-1).build();
        }

        List<String> images = new ArrayList<>(sourceMapper.selectImages(spuId));
        String mainImage = StringUtils.hasText(spu.getMainImage())
                ? spu.getMainImage()
                : (images.isEmpty() ? null : images.get(0));
        if (StringUtils.hasText(mainImage) && !images.contains(mainImage)) {
            images.add(0, mainImage);
        }
        String brandName = spu.getBrandId() == null ? null : sourceMapper.selectBrandName(spu.getBrandId());
        SyncRows.PriceAgg price = sourceMapper.selectPriceAgg(spuId);
        List<Long> categoryIds = sourceMapper.selectCategoryIds(spuId);

        return builder
                .spuCode(spu.getSpuCode())
                .spuName(spu.getSpuName())
                .subtitle(spu.getSubtitle())
                .brandId(spu.getBrandId())
                .brandName(brandName)
                .categoryIds(categoryIds)
                .mainImage(mainImage)
                .images(images)
                .minPrice(price == null ? null : price.getMinPrice())
                .maxPrice(price == null ? null : price.getMaxPrice())
                .skuCount(price == null || price.getSkuCount() == null ? 0 : price.getSkuCount().intValue())
                .status(spu.getProductStatus())
                .publishedAt(spu.getPublishedAt() == null
                        ? null : spu.getPublishedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
                .attributes(toAttributeDocs(sourceMapper.selectAttributes(spuId)))
                .specs(toSpecDocs(sourceMapper.selectSpecs(spuId)))
                .suggest(buildSuggest(spu.getSpuName(), brandName, version, categoryIds))
                .build();
    }

    private List<SpuSearchDocument.AttributeDoc> toAttributeDocs(List<SyncRows.Attribute> rows) {
        List<SpuSearchDocument.AttributeDoc> docs = new ArrayList<>(rows.size());
        for (SyncRows.Attribute row : rows) {
            String text = flatten(row.getValueJson());
            docs.add(SpuSearchDocument.AttributeDoc.builder()
                    .attributeId(row.getAttributeId())
                    .attributeName(row.getAttributeName())
                    .valueText(text)
                    .valueKeyword(truncate(text, KEYWORD_MAX_LENGTH))
                    .build());
        }
        return docs;
    }

    private List<SpuSearchDocument.SpecDoc> toSpecDocs(List<SyncRows.Spec> rows) {
        List<SpuSearchDocument.SpecDoc> docs = new ArrayList<>(rows.size());
        for (SyncRows.Spec row : rows) {
            docs.add(SpuSearchDocument.SpecDoc.builder()
                    .specId(row.getSpecId())
                    .specName(row.getSpecName())
                    .valueId(row.getValueId())
                    .valueName(row.getValueName())
                    .build());
        }
        return docs;
    }

    private Map<String, Object> buildSuggest(String spuName, String brandName,
                                             SyncRows.SyncVersion version, List<Long> categoryIds) {
        LinkedHashSet<String> inputs = new LinkedHashSet<>();
        if (StringUtils.hasText(spuName)) {
            inputs.add(spuName);
        }
        if (StringUtils.hasText(brandName)) {
            inputs.add(brandName);
        }
        Map<String, Object> contexts = new LinkedHashMap<>();
        contexts.put("shopId", List.of(String.valueOf(version.getShopId())));
        contexts.put("tenantId", List.of(String.valueOf(version.getTenantId())));
        if (!categoryIds.isEmpty()) {
            contexts.put("categoryId", categoryIds.stream().map(String::valueOf).toList());
        }
        Map<String, Object> suggest = new LinkedHashMap<>();
        suggest.put("input", new ArrayList<>(inputs));
        suggest.put("contexts", contexts);
        return suggest;
    }

    /** 将属性 JSON 值拍平为可检索文本。 */
    private String flatten(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            Object value = objectMapper.readValue(json, Object.class);
            return flattenValue(value);
        } catch (Exception e) {
            log.debug("[SYNC] 属性 JSON 解析失败，按原文处理 json={}", json);
            return json;
        }
    }

    private String flattenValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String text) {
            return text;
        }
        if (value instanceof Collection<?> collection) {
            return collection.stream()
                    .map(this::flattenValue)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(","));
        }
        return String.valueOf(value);
    }

    private String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength);
    }
}
