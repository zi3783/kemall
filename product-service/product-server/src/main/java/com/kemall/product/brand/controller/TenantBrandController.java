package com.kemall.product.brand.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.brand.BrandInfo;
import com.kemall.product.api.dto.brand.CreateBrandRequest;
import com.kemall.product.api.dto.brand.UpdateBrandRequest;
import com.kemall.product.api.dto.brand.UpdateBrandStatusRequest;
import com.kemall.product.brand.application.service.BrandAppService;
import com.kemall.product.brand.application.support.BrandScopeFactory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户品牌管理接口（按 JWT 中的 tenantId 做数据隔离）。
 */
@RestController
@RequestMapping("/v1/tenant/brands")
@RequiredArgsConstructor
@Tag(name = "租户品牌管理")
public class TenantBrandController {

    private final BrandAppService brandAppService;

    @Operation(summary = "租户品牌分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:tenant:brand:list')")
    public Result<PageResult<BrandInfo>> page(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(brandAppService.page(
                BrandScopeFactory.requireTenant(), status, keyword, page, size));
    }

    @Operation(summary = "租户品牌详情")
    @GetMapping("/{brandId}")
    @PreAuthorize("hasAuthority('product:tenant:brand:read')")
    public Result<BrandInfo> get(@PathVariable Long brandId) {
        return Result.success(brandAppService.get(BrandScopeFactory.requireTenant(), brandId));
    }

    @Operation(summary = "新增租户品牌")
    @PostMapping
    @PreAuthorize("hasAuthority('product:tenant:brand:create')")
    public Result<BrandInfo> create(@Valid @RequestBody CreateBrandRequest request) {
        return Result.success(brandAppService.create(BrandScopeFactory.requireTenant(), request));
    }

    @Operation(summary = "修改租户品牌")
    @PutMapping("/{brandId}")
    @PreAuthorize("hasAuthority('product:tenant:brand:update')")
    public Result<BrandInfo> update(@PathVariable Long brandId,
                                    @Valid @RequestBody UpdateBrandRequest request) {
        return Result.success(brandAppService.update(
                BrandScopeFactory.requireTenant(), brandId, request));
    }

    @Operation(summary = "删除租户品牌")
    @DeleteMapping("/{brandId}")
    @PreAuthorize("hasAuthority('product:tenant:brand:delete')")
    public Result<Void> delete(@PathVariable Long brandId) {
        brandAppService.delete(BrandScopeFactory.requireTenant(), brandId);
        return Result.success();
    }

    @Operation(summary = "租户品牌启用/禁用")
    @PatchMapping("/{brandId}/status")
    @PreAuthorize("hasAuthority('product:tenant:brand:status')")
    public Result<Void> changeStatus(@PathVariable Long brandId,
                                     @Valid @RequestBody UpdateBrandStatusRequest request) {
        brandAppService.changeStatus(
                BrandScopeFactory.requireTenant(), brandId, request.getStatus());
        return Result.success();
    }
}
