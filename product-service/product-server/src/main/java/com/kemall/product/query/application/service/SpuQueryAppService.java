package com.kemall.product.query.application.service;

import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import com.kemall.product.api.dto.query.PlatformSpuDetailInfo;
import com.kemall.product.api.dto.query.PlatformSpuInfo;
import com.kemall.product.api.dto.spu.SpuInfo;
import com.kemall.product.query.application.support.SpuSortResolver;
import com.kemall.product.query.domain.exception.QueryBusinessException;
import com.kemall.product.query.domain.exception.QueryErrorCode;
import com.kemall.product.sku.domain.repository.SkuRepository;
import com.kemall.product.spu.application.support.SpuScopeFactory;
import com.kemall.product.spu.domain.exception.SpuBusinessException;
import com.kemall.product.spu.domain.exception.SpuErrorCode;
import com.kemall.product.spu.domain.model.ProductSpu;
import com.kemall.product.spu.domain.repository.SpuCategoryRepository;
import com.kemall.product.spu.domain.repository.SpuQueryCriteria;
import com.kemall.product.spu.domain.repository.SpuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 商品查询应用服务：商家后台查询（9.1）与平台后台查询（9.2）。
 */
@Service
@RequiredArgsConstructor
public class SpuQueryAppService {

    private final SpuRepository spuRepository;

    private final SpuCategoryRepository spuCategoryRepository;

    private final SkuRepository skuRepository;

    /** 商家后台商品列表。 */
    public PageResult<SpuInfo> shopPage(SpuScopeFactory.ShopScope scope,
                                        String keyword, String skuCode, Integer status, Long brandId,
                                        Long categoryId,
                                        LocalDateTime createdFrom, LocalDateTime createdTo,
                                        LocalDateTime updatedFrom, LocalDateTime updatedTo,
                                        String sortBy, String sortDir, int page, int size) {
        validateStatus(status);
        validateTimeRange(createdFrom, createdTo);
        validateTimeRange(updatedFrom, updatedTo);
        SpuSortResolver.SortSpec sort = SpuSortResolver.resolve(sortBy, sortDir);

        Collection<Long> spuIds = resolveSpuIds(
                categoryId == null ? null
                        : spuCategoryRepository.findSpuIdsByCategory(scope.tenantId(), scope.shopId(), categoryId),
                StringUtils.hasText(skuCode) ? skuCode : null,
                code -> skuRepository.findSpuIdsBySkuCode(scope.tenantId(), scope.shopId(), code));
        if (spuIds != null && spuIds.isEmpty()) {
            return PageResult.of(List.of(), 0L, page, size);
        }

        PageQuery query = PageQuery.of(page, size);
        SpuQueryCriteria criteria = new SpuQueryCriteria(
                scope.tenantId(), scope.shopId(), keyword, status, brandId, spuIds,
                createdFrom, createdTo, updatedFrom, updatedTo, sort.field(), sort.ascending());
        List<SpuInfo> records = spuRepository.findPage(criteria, query.offset(), (int) query.size())
                .stream()
                .map(this::toInfo)
                .toList();
        long total = spuRepository.count(criteria);
        return PageResult.of(records, total, query.page(), query.size());
    }

    /** 平台后台全平台商品列表。 */
    public PageResult<PlatformSpuInfo> platformPage(Long tenantId, Long shopId,
                                                     String keyword, String skuCode, Integer status,
                                                     Long brandId, Long categoryId,
                                                     LocalDateTime createdFrom, LocalDateTime createdTo,
                                                     LocalDateTime updatedFrom, LocalDateTime updatedTo,
                                                     String sortBy, String sortDir, int page, int size) {
        requirePlatform();
        validateStatus(status);
        validateTimeRange(createdFrom, createdTo);
        validateTimeRange(updatedFrom, updatedTo);
        SpuSortResolver.SortSpec sort = SpuSortResolver.resolve(sortBy, sortDir);

        Collection<Long> spuIds = resolveSpuIds(
                categoryId == null ? null
                        : spuCategoryRepository.findSpuIdsByCategoryGlobal(categoryId),
                StringUtils.hasText(skuCode) ? skuCode : null,
                skuRepository::findSpuIdsBySkuCodeGlobal);
        if (spuIds != null && spuIds.isEmpty()) {
            return PageResult.of(List.of(), 0L, page, size);
        }

        PageQuery query = PageQuery.of(page, size);
        SpuQueryCriteria criteria = new SpuQueryCriteria(
                tenantId, shopId, keyword, status, brandId, spuIds,
                createdFrom, createdTo, updatedFrom, updatedTo, sort.field(), sort.ascending());
        List<PlatformSpuInfo> records = spuRepository.findPage(criteria, query.offset(), (int) query.size())
                .stream()
                .map(this::toPlatformInfo)
                .toList();
        long total = spuRepository.count(criteria);
        return PageResult.of(records, total, query.page(), query.size());
    }

    /** 平台后台商品详情（跨租户，含富文本内容）。 */
    public PlatformSpuDetailInfo platformGet(Long spuId) {
        requirePlatform();
        ProductSpu spu = spuRepository.findByIdGlobal(spuId)
                .orElseThrow(() -> new SpuBusinessException(
                        SpuErrorCode.SPU_NOT_FOUND, Map.of("spuId", spuId)));
        return toPlatformDetail(spu);
    }

    /**
     * 合并「分类反查」与「SKU 编码反查」得到的 spuId 集合；两者都为空时返回 null（不限制）。
     */
    private Collection<Long> resolveSpuIds(List<Long> byCategory, String skuCode,
                                           java.util.function.Function<String, List<Long>> skuLookup) {
        Set<Long> result = byCategory == null ? null : new HashSet<>(byCategory);
        if (skuCode != null) {
            Set<Long> bySku = new HashSet<>(skuLookup.apply(skuCode));
            if (result == null) {
                result = bySku;
            } else {
                result.retainAll(bySku);
            }
        }
        return result;
    }

    private void requirePlatform() {
        LoginUser principal = UserContext.required();
        if (!principal.inPlatformWorkspace()) {
            throw new QueryBusinessException(QueryErrorCode.PLATFORM_SCOPE_REQUIRED);
        }
    }

    private void validateStatus(Integer status) {
        if (status != null && status != ProductSpu.STATUS_DRAFT
                && status != ProductSpu.STATUS_ON_SHELF && status != ProductSpu.STATUS_OFF_SHELF) {
            throw new SpuBusinessException(SpuErrorCode.SPU_STATUS_INVALID, Map.of("status", status));
        }
    }

    private void validateTimeRange(LocalDateTime from, LocalDateTime to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new QueryBusinessException(QueryErrorCode.TIME_RANGE_INVALID,
                    Map.of("from", from, "to", to));
        }
    }

    private SpuInfo toInfo(ProductSpu spu) {
        return SpuInfo.builder()
                .id(spu.getId())
                .spuCode(spu.getSpuCode())
                .spuName(spu.getSpuName())
                .subtitle(spu.getSubtitle())
                .brandId(spu.getBrandId())
                .mainImage(spu.getMainImage())
                .description(spu.getDescription())
                .detailContent(spu.getDetailContent())
                .productStatus(spu.getProductStatus())
                .version(spu.getVersion())
                .publishedAt(spu.getPublishedAt())
                .createdAt(spu.getCreatedAt())
                .updatedAt(spu.getUpdatedAt())
                .build();
    }

    private PlatformSpuInfo toPlatformInfo(ProductSpu spu) {
        return PlatformSpuInfo.builder()
                .id(spu.getId())
                .tenantId(spu.getTenantId())
                .shopId(spu.getShopId())
                .spuCode(spu.getSpuCode())
                .spuName(spu.getSpuName())
                .subtitle(spu.getSubtitle())
                .brandId(spu.getBrandId())
                .mainImage(spu.getMainImage())
                .productStatus(spu.getProductStatus())
                .version(spu.getVersion())
                .publishedAt(spu.getPublishedAt())
                .createdAt(spu.getCreatedAt())
                .updatedAt(spu.getUpdatedAt())
                .build();
    }

    private PlatformSpuDetailInfo toPlatformDetail(ProductSpu spu) {
        return PlatformSpuDetailInfo.builder()
                .id(spu.getId())
                .tenantId(spu.getTenantId())
                .shopId(spu.getShopId())
                .spuCode(spu.getSpuCode())
                .spuName(spu.getSpuName())
                .subtitle(spu.getSubtitle())
                .brandId(spu.getBrandId())
                .mainImage(spu.getMainImage())
                .description(spu.getDescription())
                .detailContent(spu.getDetailContent())
                .productStatus(spu.getProductStatus())
                .version(spu.getVersion())
                .publishedAt(spu.getPublishedAt())
                .createdAt(spu.getCreatedAt())
                .updatedAt(spu.getUpdatedAt())
                .build();
    }
}
