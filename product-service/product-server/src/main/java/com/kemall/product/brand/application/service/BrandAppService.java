package com.kemall.product.brand.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.product.api.dto.brand.BrandInfo;
import com.kemall.product.api.dto.brand.CreateBrandRequest;
import com.kemall.product.api.dto.brand.UpdateBrandRequest;
import com.kemall.product.api.enums.BrandStatus;
import com.kemall.product.brand.application.support.BrandScope;
import com.kemall.product.brand.domain.exception.BrandBusinessException;
import com.kemall.product.brand.domain.exception.BrandErrorCode;
import com.kemall.product.brand.domain.exception.BrandNotFoundException;
import com.kemall.product.brand.domain.model.Brand;
import com.kemall.product.brand.domain.repository.BrandRepository;
import com.kemall.product.sync.domain.repository.SyncVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * 品牌应用服务：平台品牌与租户品牌共用，通过 {@link BrandScope} 隔离数据。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BrandAppService {

    private final BrandRepository brandRepository;

    private final SyncVersionRepository syncVersionRepository;

    public PageResult<BrandInfo> page(BrandScope scope, Integer status, String keyword, int page, int size) {
        validateStatus(status);
        PageQuery query = PageQuery.of(page, size);
        List<BrandInfo> records = brandRepository
                .findPageInScope(scope.brandScope(), scope.tenantId(), status, keyword,
                        query.offset(), (int) query.size())
                .stream()
                .map(this::toInfo)
                .toList();
        long total = brandRepository.countInScope(scope.brandScope(), scope.tenantId(), status, keyword);
        return PageResult.of(records, total, query.page(), query.size());
    }

    public BrandInfo get(BrandScope scope, Long brandId) {
        return toInfo(requireBrand(scope, brandId));
    }

    @Transactional(rollbackFor = Exception.class)
    public BrandInfo create(BrandScope scope, CreateBrandRequest request) {
        int status = request.getStatus() == null ? BrandStatus.ENABLED.getCode() : request.getStatus();
        validateStatus(status);
        if (brandRepository.existsByCode(scope.brandScope(), scope.tenantId(), request.getBrandCode(), null)) {
            throw new BrandBusinessException(BrandErrorCode.BRAND_CODE_DUPLICATED,
                    Map.of("brandCode", request.getBrandCode()));
        }
        if (brandRepository.existsByName(scope.brandScope(), scope.tenantId(), request.getBrandName(), null)) {
            throw new BrandBusinessException(BrandErrorCode.BRAND_NAME_DUPLICATED,
                    Map.of("brandName", request.getBrandName()));
        }

        Brand brand = Brand.builder()
                .id(IdWorker.getId())
                .brandScope(scope.brandScope())
                .tenantId(scope.tenantId())
                .shopId(0L)
                .brandCode(request.getBrandCode())
                .brandName(request.getBrandName())
                .brandLogo(request.getBrandLogo())
                .brandDescription(request.getBrandDescription())
                .status(status)
                .build();
        try {
            brandRepository.insert(brand);
        } catch (DuplicateKeyException e) {
            throw new BrandBusinessException(BrandErrorCode.BRAND_DUPLICATED,
                    Map.of("brandCode", request.getBrandCode(), "brandName", request.getBrandName()));
        }
        log.info("[BRAND] 新增品牌 scope={} brandId={} code={}",
                scope, brand.getId(), brand.getBrandCode());
        return toInfo(brand);
    }

    @Transactional(rollbackFor = Exception.class)
    public BrandInfo update(BrandScope scope, Long brandId, UpdateBrandRequest request) {
        requireBrand(scope, brandId);
        if (brandRepository.existsByName(scope.brandScope(), scope.tenantId(),
                request.getBrandName(), brandId)) {
            throw new BrandBusinessException(BrandErrorCode.BRAND_NAME_DUPLICATED,
                    Map.of("brandName", request.getBrandName()));
        }
        try {
            brandRepository.updateBasic(brandId, request.getBrandName(),
                    request.getBrandLogo(), request.getBrandDescription());
        } catch (DuplicateKeyException e) {
            throw new BrandBusinessException(BrandErrorCode.BRAND_DUPLICATED,
                    Map.of("brandName", request.getBrandName()));
        }
        log.info("[BRAND] 修改品牌 scope={} brandId={}", scope, brandId);
        syncVersionRepository.bumpByBrand(brandId);
        return toInfo(requireBrand(scope, brandId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(BrandScope scope, Long brandId) {
        requireBrand(scope, brandId);
        if (brandRepository.countSpuReferences(brandId) > 0) {
            throw new BrandBusinessException(BrandErrorCode.BRAND_REFERENCED_BY_SPU,
                    Map.of("brandId", brandId));
        }
        brandRepository.softDelete(brandId);
        log.info("[BRAND] 删除品牌 scope={} brandId={}", scope, brandId);
    }

    public void changeStatus(BrandScope scope, Long brandId, Integer status) {
        validateStatus(status);
        requireBrand(scope, brandId);
        brandRepository.updateStatus(brandId, status);
        log.info("[BRAND] 品牌状态变更 scope={} brandId={} status={}", scope, brandId, status);
    }

    /**
     * 品牌使用范围校验：平台品牌全平台可用，租户品牌仅本租户可用。
     *
     * <p>供商品（SPU）关联品牌时调用。</p>
     */
    public BrandInfo requireUsableBrand(Long brandId, long tenantId) {
        return brandRepository.findUsableBrand(brandId, tenantId)
                .map(this::toInfo)
                .orElseThrow(() -> new BrandBusinessException(BrandErrorCode.BRAND_NOT_USABLE,
                        Map.of("brandId", brandId, "tenantId", tenantId)));
    }

    private Brand requireBrand(BrandScope scope, Long brandId) {
        return brandRepository.findByIdInScope(brandId, scope.brandScope(), scope.tenantId())
                .orElseThrow(() -> new BrandNotFoundException(brandId));
    }

    private void validateStatus(Integer status) {
        if (status != null && BrandStatus.fromCode(status) == null) {
            throw new BrandBusinessException(BrandErrorCode.BRAND_REQUEST_INVALID,
                    Map.of("status", String.valueOf(status)));
        }
    }

    private BrandInfo toInfo(Brand brand) {
        return BrandInfo.builder()
                .id(brand.getId())
                .brandScope(brand.getBrandScope())
                .tenantId(brand.getTenantId())
                .brandCode(brand.getBrandCode())
                .brandName(brand.getBrandName())
                .brandLogo(brand.getBrandLogo())
                .brandDescription(brand.getBrandDescription())
                .status(brand.getStatus())
                .createdAt(brand.getCreatedAt())
                .updatedAt(brand.getUpdatedAt())
                .build();
    }
}
