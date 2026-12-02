package com.kemall.product.spu.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.product.api.dto.spu.CreateSpuRequest;
import com.kemall.product.api.dto.spu.PublishCheckResult;
import com.kemall.product.api.dto.spu.SpuInfo;
import com.kemall.product.api.dto.spu.UpdateSpuRequest;
import com.kemall.product.brand.application.service.BrandAppService;
import com.kemall.product.spu.application.support.SpuScopeFactory;
import com.kemall.product.spu.domain.exception.SpuBusinessException;
import com.kemall.product.spu.domain.exception.SpuErrorCode;
import com.kemall.product.spu.domain.model.ProductSpu;
import com.kemall.product.spu.domain.repository.SpuCategoryRepository;
import com.kemall.product.spu.domain.repository.SpuRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * SPU 应用服务：基础资料 + 生命周期。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpuAppService {

    private final SpuRepository spuRepository;

    private final SpuCategoryRepository spuCategoryRepository;

    private final BrandAppService brandAppService;

    private final SpuPublishValidator spuPublishValidator;

    public PageResult<SpuInfo> page(SpuScopeFactory.ShopScope scope, String keyword, Integer status,
                                    Long brandId, Long categoryId, int page, int size) {
        validateStatus(status);
        Collection<Long> spuIds = null;
        if (categoryId != null) {
            spuIds = spuCategoryRepository.findSpuIdsByCategory(scope.tenantId(), scope.shopId(), categoryId);
            if (spuIds.isEmpty()) {
                return PageResult.of(List.of(), 0L, page, size);
            }
        }
        PageQuery query = PageQuery.of(page, size);
        List<SpuInfo> records = spuRepository.findPage(scope.tenantId(), scope.shopId(), keyword, status,
                        brandId, spuIds, query.offset(), (int) query.size())
                .stream()
                .map(this::toInfo)
                .toList();
        long total = spuRepository.count(scope.tenantId(), scope.shopId(), keyword, status, brandId, spuIds);
        return PageResult.of(records, total, query.page(), query.size());
    }

    public SpuInfo get(SpuScopeFactory.ShopScope scope, Long spuId) {
        return toInfo(requireSpu(scope, spuId));
    }

    @Transactional(rollbackFor = Exception.class)
    public SpuInfo create(SpuScopeFactory.ShopScope scope, CreateSpuRequest request) {
        if (spuRepository.existsByCode(scope.tenantId(), scope.shopId(), request.getSpuCode(), null)) {
            throw new SpuBusinessException(SpuErrorCode.SPU_CODE_DUPLICATED,
                    Map.of("spuCode", request.getSpuCode()));
        }
        if (request.getBrandId() != null) {
            brandAppService.requireUsableBrand(request.getBrandId(), scope.tenantId());
        }
        ProductSpu spu = ProductSpu.builder()
                .id(IdWorker.getId())
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .spuCode(request.getSpuCode())
                .spuName(request.getSpuName())
                .subtitle(request.getSubtitle())
                .brandId(request.getBrandId())
                .description(request.getDescription())
                .detailContent(request.getDetailContent())
                .productStatus(ProductSpu.STATUS_DRAFT)
                .version(0)
                .build();
        try {
            spuRepository.insert(spu);
        } catch (DuplicateKeyException e) {
            throw new SpuBusinessException(SpuErrorCode.SPU_CODE_DUPLICATED,
                    Map.of("spuCode", request.getSpuCode()));
        }
        log.info("[SPU] 新增商品 spuId={} code={} tenant={} shop={}",
                spu.getId(), spu.getSpuCode(), scope.tenantId(), scope.shopId());
        return toInfo(spu);
    }

    @Transactional(rollbackFor = Exception.class)
    public SpuInfo update(SpuScopeFactory.ShopScope scope, Long spuId, UpdateSpuRequest request) {
        ProductSpu current = requireSpu(scope, spuId);
        // 上架后限制：品牌不可变更；名称/副标题/描述/详情可改；SPU 编码本就不在修改请求中
        if (current.isOnShelf() && !Objects.equals(current.getBrandId(), request.getBrandId())) {
            throw new SpuBusinessException(SpuErrorCode.SPU_FIELD_LOCKED_ON_SHELF,
                    Map.of("spuId", spuId, "field", "brandId"));
        }
        if (request.getBrandId() != null && !Objects.equals(current.getBrandId(), request.getBrandId())) {
            brandAppService.requireUsableBrand(request.getBrandId(), scope.tenantId());
        }
        current.setSpuName(request.getSpuName());
        current.setSubtitle(request.getSubtitle());
        current.setBrandId(request.getBrandId());
        current.setDescription(request.getDescription());
        current.setDetailContent(request.getDetailContent());
        int affected = spuRepository.updateBasic(current, request.getVersion());
        if (affected == 0) {
            throw new SpuBusinessException(SpuErrorCode.SPU_VERSION_CONFLICT,
                    Map.of("spuId", spuId, "version", request.getVersion()));
        }
        log.info("[SPU] 修改商品 spuId={} version={}->{}", spuId, request.getVersion(), request.getVersion() + 1);
        return toInfo(requireSpu(scope, spuId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(SpuScopeFactory.ShopScope scope, Long spuId) {
        ProductSpu current = requireSpu(scope, spuId);
        if (current.isOnShelf()) {
            throw new SpuBusinessException(SpuErrorCode.SPU_DELETE_NOT_ALLOWED, Map.of("spuId", spuId));
        }
        spuCategoryRepository.deleteBySpuId(scope.tenantId(), scope.shopId(), spuId);
        spuRepository.softDelete(spuId);
        log.info("[SPU] 删除商品 spuId={}", spuId);
    }

    /** 上架 / 重新上架：需通过全部发布校验。 */
    @Transactional(rollbackFor = Exception.class)
    public SpuInfo onShelf(SpuScopeFactory.ShopScope scope, Long spuId) {
        ProductSpu current = requireSpu(scope, spuId);
        if (current.isOnShelf()) {
            return toInfo(current);
        }
        if (current.getProductStatus() != ProductSpu.STATUS_DRAFT
                && current.getProductStatus() != ProductSpu.STATUS_OFF_SHELF) {
            throw new SpuBusinessException(SpuErrorCode.SPU_STATUS_TRANSITION_INVALID,
                    Map.of("spuId", spuId, "status", current.getProductStatus()));
        }
        spuPublishValidator.assertPublishable(current, scope);
        spuRepository.updateStatus(spuId, ProductSpu.STATUS_ON_SHELF, LocalDateTime.now());
        log.info("[SPU] 商品上架 spuId={}", spuId);
        return toInfo(requireSpu(scope, spuId));
    }

    /** 下架：仅上架中可下架。 */
    @Transactional(rollbackFor = Exception.class)
    public SpuInfo offShelf(SpuScopeFactory.ShopScope scope, Long spuId) {
        ProductSpu current = requireSpu(scope, spuId);
        if (!current.isOnShelf()) {
            throw new SpuBusinessException(SpuErrorCode.SPU_STATUS_TRANSITION_INVALID,
                    Map.of("spuId", spuId, "status", current.getProductStatus()));
        }
        spuRepository.updateStatus(spuId, ProductSpu.STATUS_OFF_SHELF, null);
        log.info("[SPU] 商品下架 spuId={}", spuId);
        return toInfo(requireSpu(scope, spuId));
    }

    /** 发布校验（不修改状态）。 */
    public PublishCheckResult publishCheck(SpuScopeFactory.ShopScope scope, Long spuId) {
        ProductSpu current = requireSpu(scope, spuId);
        return spuPublishValidator.validate(current, scope);
    }

    public ProductSpu requireSpu(SpuScopeFactory.ShopScope scope, Long spuId) {
        return spuRepository.findByIdInScope(scope.tenantId(), scope.shopId(), spuId)
                .orElseThrow(() -> new SpuBusinessException(SpuErrorCode.SPU_NOT_FOUND,
                        Map.of("spuId", spuId)));
    }

    private void validateStatus(Integer status) {
        if (status != null && status != ProductSpu.STATUS_DRAFT
                && status != ProductSpu.STATUS_ON_SHELF && status != ProductSpu.STATUS_OFF_SHELF) {
            throw new SpuBusinessException(SpuErrorCode.SPU_STATUS_INVALID, Map.of("status", status));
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
}
