package com.kemall.product.spu.application.service;

import com.kemall.product.api.dto.spu.PublishCheckItem;
import com.kemall.product.api.dto.spu.PublishCheckResult;
import com.kemall.product.brand.domain.repository.BrandRepository;
import com.kemall.product.category.domain.model.Category;
import com.kemall.product.category.domain.repository.CategoryRepository;
import com.kemall.product.spu.application.support.SpuScopeFactory;
import com.kemall.product.spu.domain.exception.SpuBusinessException;
import com.kemall.product.spu.domain.exception.SpuErrorCode;
import com.kemall.product.spu.domain.model.ProductSpu;
import com.kemall.product.spu.domain.model.SpuCategoryLink;
import com.kemall.product.spu.domain.repository.SpuCategoryRepository;
import com.kemall.product.spu.infrastructure.persistence.mapper.SpuPublishReferenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 商品发布校验器（7.7）：聚合全部校验项，不 fail-fast。
 */
@Component
@RequiredArgsConstructor
public class SpuPublishValidator {

    private static final int CATEGORY_TYPE_PLATFORM = 1;

    private static final int CATEGORY_TYPE_SHOP = 2;

    private static final int CATEGORY_STATUS_ENABLED = 1;

    private final SpuCategoryRepository spuCategoryRepository;

    private final CategoryRepository categoryRepository;

    private final BrandRepository brandRepository;

    private final SpuPublishReferenceMapper referenceMapper;

    public PublishCheckResult validate(ProductSpu spu, SpuScopeFactory.ShopScope scope) {
        long tenantId = spu.getTenantId();
        long shopId = spu.getShopId();
        Long spuId = spu.getId();
        List<PublishCheckItem> items = new ArrayList<>(17);

        // 1. 基础资料
        add(items, "BASIC_INFO", "SPU 基础资料完整",
                StringUtils.hasText(spu.getSpuCode()) && StringUtils.hasText(spu.getSpuName()));

        // 2. 品牌（可空，非空时必须可用且启用）
        boolean brandValid = spu.getBrandId() == null
                || brandRepository.findUsableBrand(spu.getBrandId(), tenantId).isPresent();
        add(items, "BRAND", "商品品牌符合要求", brandValid);

        // 3-5. 分类
        List<SpuCategoryLink> links = spuCategoryRepository.findBySpuId(tenantId, shopId, spuId);
        List<SpuCategoryLink> platformLinks = links.stream()
                .filter(link -> link.getCategoryType() == CATEGORY_TYPE_PLATFORM)
                .toList();
        List<SpuCategoryLink> shopLinks = links.stream()
                .filter(link -> link.getCategoryType() == CATEGORY_TYPE_SHOP)
                .toList();
        add(items, "PLATFORM_CATEGORY_BOUND", "平台分类已关联", platformLinks.size() == 1);

        Map<Long, Category> platformCategories = loadCategories(platformLinks, CATEGORY_TYPE_PLATFORM, 0L, 0L);
        boolean platformValid = platformLinks.size() == 1
                && isEnabled(platformCategories.get(platformLinks.get(0).getCategoryId()));
        add(items, "PLATFORM_CATEGORY_VALID", "平台分类有效", platformValid);

        Map<Long, Category> shopCategories = loadCategories(shopLinks, CATEGORY_TYPE_SHOP, tenantId, shopId);
        boolean shopValid = shopLinks.stream()
                .allMatch(link -> isEnabled(shopCategories.get(link.getCategoryId())));
        add(items, "SHOP_CATEGORY_VALID", "商家分类关联有效", shopValid);

        // 6-7. 属性（写入时已做类型格式校验，这里校验必填覆盖与空值）
        long missingRequired = referenceMapper.countMissingRequiredAttributes(tenantId, shopId, spuId);
        add(items, "REQUIRED_ATTRIBUTES", "必填属性已填写", missingRequired == 0);
        long emptyValues = referenceMapper.countEmptyAttributeValues(tenantId, shopId, spuId);
        add(items, "ATTRIBUTE_VALUE_FORMAT", "属性值格式合法", emptyValues == 0);

        // 8. 销售规格
        long emptyAxes = referenceMapper.countEmptySpecAxes(tenantId, shopId, spuId);
        add(items, "SPEC_VALID", "销售规格合法", emptyAxes == 0);

        // 9-13. SKU
        long skuTotal = referenceMapper.countSkus(tenantId, shopId, spuId);
        add(items, "SKU_EXISTS", "SKU 存在", skuTotal > 0);
        add(items, "SKU_ENABLED", "至少一个有效 SKU",
                referenceMapper.countEnabledSkus(tenantId, shopId, spuId) > 0);
        add(items, "SKU_SPEC_UNIQUE", "SKU 规格组合唯一",
                referenceMapper.countDuplicateSpecHash(tenantId, shopId, spuId) == 0);
        add(items, "SKU_PRICE_VALID", "SKU 价格有效",
                referenceMapper.countInvalidPriceSkus(tenantId, shopId, spuId) == 0);
        add(items, "SKU_STATUS_VALID", "SKU 状态有效",
                referenceMapper.countInvalidStatusSkus(tenantId, shopId, spuId) == 0);

        // 14-15. 媒体
        long mainImages = referenceMapper.countMainImages(tenantId, shopId, spuId);
        add(items, "MAIN_IMAGE_EXISTS", "商品主图存在", mainImages > 0);
        add(items, "MEDIA_VALID", "商品媒体满足要求", mainImages > 0);

        // 16. 详情（详情内容或详情媒体满足其一）
        boolean detailValid = StringUtils.hasText(spu.getDetailContent())
                || referenceMapper.countDetailMedia(tenantId, shopId, spuId) > 0;
        add(items, "DETAIL_VALID", "商品详情满足要求", detailValid);

        // 17. 店铺归属
        add(items, "SHOP_OWNERSHIP", "商品属于当前店铺",
                tenantId == scope.tenantId() && shopId == scope.shopId());

        boolean passed = items.stream().allMatch(PublishCheckItem::isPassed);
        return PublishCheckResult.builder().spuId(spuId).passed(passed).items(items).build();
    }

    /** 上架前置校验：存在失败项时抛出 409，并携带失败项编码。 */
    public void assertPublishable(ProductSpu spu, SpuScopeFactory.ShopScope scope) {
        PublishCheckResult result = validate(spu, scope);
        if (!result.isPassed()) {
            List<String> failures = result.getItems().stream()
                    .filter(item -> !item.isPassed())
                    .map(PublishCheckItem::getCode)
                    .toList();
            throw new SpuBusinessException(SpuErrorCode.SPU_PUBLISH_CHECK_FAILED,
                    Map.of("spuId", spu.getId(), "failures", failures));
        }
    }

    private Map<Long, Category> loadCategories(List<SpuCategoryLink> links, int categoryType,
                                               long tenantId, long shopId) {
        if (links.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = links.stream().map(SpuCategoryLink::getCategoryId).toList();
        return categoryRepository.findByIdsInScope(ids, categoryType, tenantId, shopId).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));
    }

    private boolean isEnabled(Category category) {
        return category != null && category.getStatus() != null
                && category.getStatus() == CATEGORY_STATUS_ENABLED;
    }

    private void add(List<PublishCheckItem> items, String code, String message, boolean passed) {
        items.add(PublishCheckItem.builder().code(code).message(message).passed(passed).build());
    }
}
