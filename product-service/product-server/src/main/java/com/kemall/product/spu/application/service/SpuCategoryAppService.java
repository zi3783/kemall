package com.kemall.product.spu.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.product.api.dto.spu.SortSpuCategoryItem;
import com.kemall.product.api.dto.spu.SortSpuCategoryRequest;
import com.kemall.product.api.dto.spu.SpuCategoryBindRequest;
import com.kemall.product.api.dto.spu.SpuCategoryInfo;
import com.kemall.product.category.domain.model.Category;
import com.kemall.product.category.domain.repository.CategoryRepository;
import com.kemall.product.spu.application.support.SpuScopeFactory;
import com.kemall.product.spu.domain.exception.SpuBusinessException;
import com.kemall.product.spu.domain.exception.SpuErrorCode;
import com.kemall.product.spu.domain.model.ProductSpu;
import com.kemall.product.spu.domain.model.SpuCategoryLink;
import com.kemall.product.spu.domain.repository.SpuCategoryRepository;
import com.kemall.product.spu.domain.repository.SpuRepository;
import com.kemall.product.sync.domain.repository.SyncVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * SPU 分类关联应用服务：一个平台分类 + 多个商家分类。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpuCategoryAppService {

    private static final int TYPE_PLATFORM = 1;

    private static final int TYPE_SHOP = 2;

    private static final int STATUS_ENABLED = 1;

    private final SpuRepository spuRepository;

    private final SpuCategoryRepository spuCategoryRepository;

    private final CategoryRepository categoryRepository;

    private final SyncVersionRepository syncVersionRepository;

    public List<SpuCategoryInfo> list(SpuScopeFactory.ShopScope scope, Long spuId) {
        requireSpu(scope, spuId);
        List<SpuCategoryLink> links = spuCategoryRepository.findBySpuId(scope.tenantId(), scope.shopId(), spuId);
        Map<Long, Category> categories = loadCategories(scope, links);
        return links.stream()
                .map(link -> {
                    Category category = categories.get(link.getCategoryId());
                    return SpuCategoryInfo.builder()
                            .categoryId(link.getCategoryId())
                            .categoryType(link.getCategoryType())
                            .categoryCode(category == null ? null : category.getCategoryCode())
                            .categoryName(category == null ? null : category.getCategoryName())
                            .categoryStatus(category == null ? null : category.getStatus())
                            .sortNo(link.getSortNo())
                            .build();
                })
                .toList();
    }

    /** 批量保存（整体覆盖）：平台分类恰好一个，商家分类 0..N。 */
    @Transactional(rollbackFor = Exception.class)
    public List<SpuCategoryInfo> save(SpuScopeFactory.ShopScope scope, Long spuId, SpuCategoryBindRequest request) {
        ProductSpu spu = requireSpu(scope, spuId);
        assertCategoryMutable(spu);

        Category platform = categoryRepository
                .findByIdInScope(request.getPlatformCategoryId(), TYPE_PLATFORM, 0L, 0L)
                .orElseThrow(() -> new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_NOT_FOUND,
                        Map.of("categoryId", request.getPlatformCategoryId(), "categoryType", TYPE_PLATFORM)));
        assertEnabled(platform);

        List<Long> shopIds = request.getShopCategoryIds() == null ? List.of() : request.getShopCategoryIds();
        Set<Long> distinctShopIds = new HashSet<>(shopIds);
        if (distinctShopIds.size() != shopIds.size()) {
            throw new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_DUPLICATED,
                    Map.of("reason", "商家分类重复"));
        }
        if (distinctShopIds.contains(request.getPlatformCategoryId())) {
            throw new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_TYPE_INVALID,
                    Map.of("categoryId", request.getPlatformCategoryId()));
        }
        if (!shopIds.isEmpty()) {
            Map<Long, Category> shopCategories = categoryRepository
                    .findByIdsInScope(shopIds, TYPE_SHOP, scope.tenantId(), scope.shopId())
                    .stream()
                    .collect(Collectors.toMap(Category::getId, Function.identity()));
            for (Long shopCategoryId : shopIds) {
                Category category = shopCategories.get(shopCategoryId);
                if (category == null) {
                    throw new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_NOT_FOUND,
                            Map.of("categoryId", shopCategoryId, "categoryType", TYPE_SHOP));
                }
                assertEnabled(category);
            }
        }

        spuCategoryRepository.deleteBySpuId(scope.tenantId(), scope.shopId(), spuId);
        List<SpuCategoryLink> links = new ArrayList<>(shopIds.size() + 1);
        links.add(SpuCategoryLink.builder()
                .id(IdWorker.getId())
                .spuId(spuId)
                .categoryId(request.getPlatformCategoryId())
                .categoryType(TYPE_PLATFORM)
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .sortNo(0)
                .build());
        int sort = 1;
        for (Long shopCategoryId : shopIds) {
            links.add(SpuCategoryLink.builder()
                    .id(IdWorker.getId())
                    .spuId(spuId)
                    .categoryId(shopCategoryId)
                    .categoryType(TYPE_SHOP)
                    .tenantId(scope.tenantId())
                    .shopId(scope.shopId())
                    .sortNo(sort++)
                    .build());
        }
        try {
            for (SpuCategoryLink link : links) {
                spuCategoryRepository.insert(link);
            }
        } catch (DuplicateKeyException e) {
            throw new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_DUPLICATED, Map.of("spuId", spuId));
        }
        log.info("[SPU-CATEGORY] 批量保存 spuId={} platform={} shopCount={}",
                spuId, request.getPlatformCategoryId(), shopIds.size());
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        return list(scope, spuId);
    }

    /** 移除单条关联；平台分类不允许单独移除（需通过批量保存替换）。 */
    @Transactional(rollbackFor = Exception.class)
    public void remove(SpuScopeFactory.ShopScope scope, Long spuId, Long categoryId) {
        ProductSpu spu = requireSpu(scope, spuId);
        assertCategoryMutable(spu);
        SpuCategoryLink target = spuCategoryRepository.findBySpuId(scope.tenantId(), scope.shopId(), spuId)
                .stream()
                .filter(link -> link.getCategoryId().equals(categoryId))
                .findFirst()
                .orElseThrow(() -> new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_NOT_FOUND,
                        Map.of("spuId", spuId, "categoryId", categoryId)));
        if (target.getCategoryType() == TYPE_PLATFORM) {
            throw new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_PLATFORM_REQUIRED,
                    Map.of("spuId", spuId, "categoryId", categoryId));
        }
        spuCategoryRepository.deleteBySpuIdAndCategoryId(spuId, categoryId);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPU-CATEGORY] 移除分类 spuId={} categoryId={}", spuId, categoryId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void sort(SpuScopeFactory.ShopScope scope, Long spuId, SortSpuCategoryRequest request) {
        ProductSpu spu = requireSpu(scope, spuId);
        assertCategoryMutable(spu);
        Map<Long, SpuCategoryLink> links = spuCategoryRepository
                .findBySpuId(scope.tenantId(), scope.shopId(), spuId)
                .stream()
                .collect(Collectors.toMap(SpuCategoryLink::getCategoryId, Function.identity()));
        Set<Long> seen = new HashSet<>();
        for (SortSpuCategoryItem item : request.getItems()) {
            if (!seen.add(item.getCategoryId())) {
                throw new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_REQUEST_INVALID,
                        Map.of("duplicatedCategoryId", item.getCategoryId()));
            }
            if (!links.containsKey(item.getCategoryId())) {
                throw new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_NOT_FOUND,
                        Map.of("spuId", spuId, "categoryId", item.getCategoryId()));
            }
        }
        for (SortSpuCategoryItem item : request.getItems()) {
            spuCategoryRepository.updateSortNo(spuId, item.getCategoryId(), item.getSortNo());
        }
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPU-CATEGORY] 分类排序 spuId={} size={}", spuId, request.getItems().size());
    }

    private Map<Long, Category> loadCategories(SpuScopeFactory.ShopScope scope, List<SpuCategoryLink> links) {
        Map<Long, Category> result = new HashMap<>();
        List<Long> platformIds = links.stream()
                .filter(link -> link.getCategoryType() == TYPE_PLATFORM)
                .map(SpuCategoryLink::getCategoryId)
                .toList();
        if (!platformIds.isEmpty()) {
            categoryRepository.findByIdsInScope(platformIds, TYPE_PLATFORM, 0L, 0L)
                    .forEach(category -> result.put(category.getId(), category));
        }
        List<Long> shopIds = links.stream()
                .filter(link -> link.getCategoryType() == TYPE_SHOP)
                .map(SpuCategoryLink::getCategoryId)
                .toList();
        if (!shopIds.isEmpty()) {
            categoryRepository.findByIdsInScope(shopIds, TYPE_SHOP, scope.tenantId(), scope.shopId())
                    .forEach(category -> result.put(category.getId(), category));
        }
        return result;
    }

    private void assertEnabled(Category category) {
        if (category.getStatus() == null || category.getStatus() != STATUS_ENABLED) {
            throw new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_STATUS_INVALID,
                    Map.of("categoryId", category.getId(), "status", String.valueOf(category.getStatus())));
        }
    }

    private void assertCategoryMutable(ProductSpu spu) {
        if (spu.isOnShelf()) {
            throw new SpuBusinessException(SpuErrorCode.SPU_CATEGORY_LOCKED_ON_SHELF,
                    Map.of("spuId", spu.getId()));
        }
    }

    private ProductSpu requireSpu(SpuScopeFactory.ShopScope scope, Long spuId) {
        return spuRepository.findByIdInScope(scope.tenantId(), scope.shopId(), spuId)
                .orElseThrow(() -> new SpuBusinessException(SpuErrorCode.SPU_NOT_FOUND,
                        Map.of("spuId", spuId)));
    }
}
