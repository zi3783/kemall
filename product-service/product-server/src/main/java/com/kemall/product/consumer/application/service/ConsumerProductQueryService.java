package com.kemall.product.consumer.application.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.product.api.dto.consumer.ConsumerAttributeInfo;
import com.kemall.product.api.dto.consumer.ConsumerCategoryTreeInfo;
import com.kemall.product.api.dto.consumer.ConsumerSkuInfo;
import com.kemall.product.api.dto.consumer.ConsumerSpecGroup;
import com.kemall.product.api.dto.consumer.ConsumerSpecValue;
import com.kemall.product.api.dto.consumer.ConsumerSpuDetailInfo;
import com.kemall.product.attribute.application.support.AttributeValueValidator;
import com.kemall.product.attribute.domain.model.Attribute;
import com.kemall.product.attribute.domain.model.SpuAttributeValue;
import com.kemall.product.attribute.domain.repository.AttributeRepository;
import com.kemall.product.attribute.domain.repository.SpuAttributeValueRepository;
import com.kemall.product.brand.domain.repository.BrandRepository;
import com.kemall.product.category.domain.model.Category;
import com.kemall.product.category.domain.repository.CategoryRepository;
import com.kemall.product.consumer.domain.exception.ConsumerBusinessException;
import com.kemall.product.consumer.domain.exception.ConsumerErrorCode;
import com.kemall.product.media.domain.model.ProductMedia;
import com.kemall.product.media.domain.repository.MediaRepository;
import com.kemall.product.sku.domain.model.Sku;
import com.kemall.product.sku.domain.repository.SkuRepository;
import com.kemall.product.specification.domain.model.Specification;
import com.kemall.product.specification.domain.model.SpecificationValue;
import com.kemall.product.specification.domain.repository.SpecificationRepository;
import com.kemall.product.specification.domain.repository.SpecificationValueRepository;
import com.kemall.product.spu.domain.model.ProductSpu;
import com.kemall.product.spu.domain.model.SpuCategoryLink;
import com.kemall.product.spu.domain.repository.SpuCategoryRepository;
import com.kemall.product.spu.domain.repository.SpuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 消费者商品查询应用服务（MySQL 强一致，供前台商品详情页）。
 */
@Service
@RequiredArgsConstructor
public class ConsumerProductQueryService {

    private static final int CATEGORY_TYPE_PLATFORM = 1;

    private static final long ROOT_PARENT_ID = 0L;

    private static final int CATEGORY_ENABLED = 1;

    private static final int MEDIA_TYPE_IMAGE = 1;

    private static final int USAGE_MAIN = 1;

    private static final int USAGE_GALLERY = 2;

    private static final TypeReference<Map<String, String>> SPEC_JSON_TYPE = new TypeReference<>() {
    };

    private final SpuRepository spuRepository;

    private final SpuCategoryRepository spuCategoryRepository;

    private final SkuRepository skuRepository;

    private final MediaRepository mediaRepository;

    private final BrandRepository brandRepository;

    private final SpuAttributeValueRepository spuAttributeValueRepository;

    private final AttributeRepository attributeRepository;

    private final SpecificationRepository specificationRepository;

    private final SpecificationValueRepository specificationValueRepository;

    private final CategoryRepository categoryRepository;

    private final AttributeValueValidator attributeValueValidator;

    private final ObjectMapper objectMapper;

    /** 商品详情（仅上架商品）。 */
    public ConsumerSpuDetailInfo detail(Long spuId) {
        ProductSpu spu = requireOnShelf(spuId);
        long tenantId = spu.getTenantId();
        long shopId = spu.getShopId();

        List<String> images = loadImages(tenantId, shopId, spuId);
        String mainImage = StringUtils.hasText(spu.getMainImage())
                ? spu.getMainImage()
                : (images.isEmpty() ? null : images.get(0));
        if (StringUtils.hasText(mainImage) && !images.contains(mainImage)) {
            images = new ArrayList<>(images);
            images.add(0, mainImage);
        }

        List<Long> categoryIds = spuCategoryRepository.findBySpuId(tenantId, shopId, spuId).stream()
                .map(SpuCategoryLink::getCategoryId)
                .toList();

        List<Sku> skus = skuRepository.findBySpuId(tenantId, shopId, spuId, Sku.STATUS_ENABLED, null);
        Long minPrice = skus.stream().map(Sku::getSalePrice).filter(Objects::nonNull)
                .min(Long::compareTo).orElse(null);
        Long maxPrice = skus.stream().map(Sku::getSalePrice).filter(Objects::nonNull)
                .max(Long::compareTo).orElse(null);

        return ConsumerSpuDetailInfo.builder()
                .spuId(spu.getId())
                .spuCode(spu.getSpuCode())
                .spuName(spu.getSpuName())
                .subtitle(spu.getSubtitle())
                .brandId(spu.getBrandId())
                .brandName(loadBrandName(spu.getBrandId(), tenantId))
                .mainImage(mainImage)
                .images(images)
                .description(spu.getDescription())
                .detailContent(spu.getDetailContent())
                .categoryIds(categoryIds)
                .attributes(loadAttributes(tenantId, shopId, spuId))
                .specs(loadSpecs(tenantId, shopId, spuId))
                .minPrice(minPrice)
                .maxPrice(maxPrice)
                .skuCount(skus.size())
                .publishedAt(spu.getPublishedAt())
                .build();
    }

    /** 上架商品的启用 SKU 列表。 */
    public List<ConsumerSkuInfo> skus(Long spuId) {
        ProductSpu spu = requireOnShelf(spuId);
        return skuRepository.findBySpuId(spu.getTenantId(), spu.getShopId(), spuId, Sku.STATUS_ENABLED, null)
                .stream()
                .map(this::toSkuInfo)
                .toList();
    }

    /** 平台分类树（仅启用节点）。 */
    public List<ConsumerCategoryTreeInfo> categoryTree() {
        List<Category> all = categoryRepository.findAllInScope(
                CATEGORY_TYPE_PLATFORM, 0L, 0L, CATEGORY_ENABLED);
        Map<Long, List<Category>> childrenByParent = all.stream()
                .collect(Collectors.groupingBy(
                        category -> category.getParentId() == null ? ROOT_PARENT_ID : category.getParentId(),
                        LinkedHashMap::new,
                        Collectors.toList()));
        return buildTree(ROOT_PARENT_ID, childrenByParent);
    }

    private ProductSpu requireOnShelf(Long spuId) {
        if (spuId == null) {
            throw new ConsumerBusinessException(ConsumerErrorCode.CONSUMER_QUERY_INVALID,
                    Map.of("reason", "spuId 不能为空"));
        }
        return spuRepository.findByIdGlobal(spuId)
                .filter(ProductSpu::isOnShelf)
                .orElseThrow(() -> new ConsumerBusinessException(ConsumerErrorCode.CONSUMER_PRODUCT_NOT_FOUND,
                        Map.of("spuId", spuId)));
    }

    private List<String> loadImages(long tenantId, long shopId, Long spuId) {
        LinkedHashSet<String> urls = new LinkedHashSet<>();
        for (ProductMedia media : mediaRepository.findBySpuId(tenantId, shopId, spuId, null, MEDIA_TYPE_IMAGE)) {
            if ((media.getMediaUsage() == USAGE_MAIN || media.getMediaUsage() == USAGE_GALLERY)
                    && StringUtils.hasText(media.getMediaUrl())) {
                urls.add(media.getMediaUrl());
            }
        }
        return new ArrayList<>(urls);
    }

    private String loadBrandName(Long brandId, long tenantId) {
        if (brandId == null) {
            return null;
        }
        return brandRepository.findUsableBrand(brandId, tenantId)
                .map(brand -> brand.getBrandName())
                .orElse(null);
    }

    private List<ConsumerAttributeInfo> loadAttributes(long tenantId, long shopId, Long spuId) {
        List<SpuAttributeValue> values = spuAttributeValueRepository.findBySpuId(tenantId, shopId, spuId);
        if (values.isEmpty()) {
            return List.of();
        }
        Map<Long, Attribute> attributes = attributeRepository
                .findUsableByIds(tenantId, shopId,
                        values.stream().map(SpuAttributeValue::getAttributeId).toList())
                .stream()
                .collect(Collectors.toMap(Attribute::getId, Function.identity()));
        return values.stream()
                .map(value -> {
                    Attribute attribute = attributes.get(value.getAttributeId());
                    if (attribute == null) {
                        return null;
                    }
                    return ConsumerAttributeInfo.builder()
                            .attributeId(attribute.getId())
                            .attributeName(attribute.getAttributeName())
                            .value(attributeValueValidator.parse(value.getValueJson()))
                            .build();
                })
                .filter(Objects::nonNull)
                .toList();
    }

    private List<ConsumerSpecGroup> loadSpecs(long tenantId, long shopId, Long spuId) {
        List<Specification> specifications = specificationRepository.findBySpuId(tenantId, shopId, spuId);
        if (specifications.isEmpty()) {
            return List.of();
        }
        Map<Long, List<SpecificationValue>> valuesBySpecification = specificationValueRepository
                .findBySpecificationIds(specifications.stream().map(Specification::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(SpecificationValue::getSpecificationId));
        return specifications.stream()
                .map(specification -> ConsumerSpecGroup.builder()
                        .specId(specification.getId())
                        .specName(specification.getSpecName())
                        .values(valuesBySpecification
                                .getOrDefault(specification.getId(), List.of())
                                .stream()
                                .map(value -> ConsumerSpecValue.builder()
                                        .valueId(value.getId())
                                        .valueName(value.getValueName())
                                        .build())
                                .toList())
                        .build())
                .toList();
    }

    private ConsumerSkuInfo toSkuInfo(Sku sku) {
        return ConsumerSkuInfo.builder()
                .id(sku.getId())
                .skuCode(sku.getSkuCode())
                .skuName(sku.getSkuName())
                .salePrice(sku.getSalePrice())
                .marketPrice(sku.getMarketPrice())
                .currency(sku.getCurrency())
                .weightGram(sku.getWeightGram())
                .status(sku.getStatus())
                .specJson(parseSpecJson(sku.getSpecJson()))
                .build();
    }

    private Map<String, String> parseSpecJson(String specJson) {
        if (!StringUtils.hasText(specJson)) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(specJson, SPEC_JSON_TYPE);
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    private List<ConsumerCategoryTreeInfo> buildTree(Long parentId, Map<Long, List<Category>> childrenByParent) {
        return childrenByParent.getOrDefault(parentId, List.of()).stream()
                .map(category -> ConsumerCategoryTreeInfo.builder()
                        .id(category.getId())
                        .parentId(category.getParentId())
                        .categoryCode(category.getCategoryCode())
                        .categoryName(category.getCategoryName())
                        .level(category.getLevel())
                        .icon(category.getIcon())
                        .sortNo(category.getSortNo())
                        .children(buildTree(category.getId(), childrenByParent))
                        .build())
                .toList();
    }
}
