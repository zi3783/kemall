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
 * 平台品牌管理接口。
 */
@RestController
@RequestMapping("/v1/platform/brands")
@RequiredArgsConstructor
@Tag(name = "平台品牌管理")
public class PlatformBrandController {

    private final BrandAppService brandAppService;

    @Operation(summary = "平台品牌分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:platform:brand:list')")
    public Result<PageResult<BrandInfo>> page(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(brandAppService.page(
                BrandScopeFactory.requirePlatform(), status, keyword, page, size));
    }

    @Operation(summary = "平台品牌详情")
    @GetMapping("/{brandId}")
    @PreAuthorize("hasAuthority('product:platform:brand:read')")
    public Result<BrandInfo> get(@PathVariable Long brandId) {
        return Result.success(brandAppService.get(BrandScopeFactory.requirePlatform(), brandId));
    }

    @Operation(summary = "新增平台品牌")
    @PostMapping
    @PreAuthorize("hasAuthority('product:platform:brand:create')")
    public Result<BrandInfo> create(@Valid @RequestBody CreateBrandRequest request) {
        return Result.success(brandAppService.create(BrandScopeFactory.requirePlatform(), request));
    }

    @Operation(summary = "修改平台品牌")
    @PutMapping("/{brandId}")
    @PreAuthorize("hasAuthority('product:platform:brand:update')")
    public Result<BrandInfo> update(@PathVariable Long brandId,
                                    @Valid @RequestBody UpdateBrandRequest request) {
        return Result.success(brandAppService.update(
                BrandScopeFactory.requirePlatform(), brandId, request));
    }

    @Operation(summary = "删除平台品牌")
    @DeleteMapping("/{brandId}")
    @PreAuthorize("hasAuthority('product:platform:brand:delete')")
    public Result<Void> delete(@PathVariable Long brandId) {
        brandAppService.delete(BrandScopeFactory.requirePlatform(), brandId);
        return Result.success();
    }

    @Operation(summary = "平台品牌启用/禁用")
    @PatchMapping("/{brandId}/status")
    @PreAuthorize("hasAuthority('product:platform:brand:status')")
    public Result<Void> changeStatus(@PathVariable Long brandId,
                                     @Valid @RequestBody UpdateBrandStatusRequest request) {
        brandAppService.changeStatus(
                BrandScopeFactory.requirePlatform(), brandId, request.getStatus());
        return Result.success();
    }
}
