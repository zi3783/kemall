package com.kemall.product.specification.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.specification.CreateSpecificationRequest;
import com.kemall.product.api.dto.specification.SortSpecificationsRequest;
import com.kemall.product.api.dto.specification.SpecCombination;
import com.kemall.product.api.dto.specification.SpecificationInfo;
import com.kemall.product.api.dto.specification.UpdateSpecificationRequest;
import com.kemall.product.specification.application.service.SkuSpecificationAppService;
import com.kemall.product.specification.application.service.SpecificationAppService;
import com.kemall.product.specification.application.support.SpecificationScopeFactory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 店铺 SPU 规格维度接口。
 */
@RestController
@RequestMapping("/v1/shop/spus/{spuId}/specifications")
@RequiredArgsConstructor
@Tag(name = "SPU 规格维度")
public class ShopSpecificationController {

    private final SpecificationAppService specificationAppService;

    private final SkuSpecificationAppService skuSpecificationAppService;

    @Operation(summary = "规格维度列表（含规格值）")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:spu:specification:list')")
    public Result<List<SpecificationInfo>> list(@PathVariable Long spuId) {
        return Result.success(specificationAppService.list(
                SpecificationScopeFactory.requireShop(), spuId));
    }

    @Operation(summary = "规格维度详情")
    @GetMapping("/{specificationId}")
    @PreAuthorize("hasAuthority('product:shop:spu:specification:read')")
    public Result<SpecificationInfo> get(@PathVariable Long spuId, @PathVariable Long specificationId) {
        return Result.success(specificationAppService.get(
                SpecificationScopeFactory.requireShop(), spuId, specificationId));
    }

    @Operation(summary = "新增规格维度")
    @PostMapping
    @PreAuthorize("hasAuthority('product:shop:spu:specification:create')")
    public Result<SpecificationInfo> create(@PathVariable Long spuId,
                                            @Valid @RequestBody CreateSpecificationRequest request) {
        return Result.success(specificationAppService.create(
                SpecificationScopeFactory.requireShop(), spuId, request));
    }

    @Operation(summary = "修改规格维度")
    @PutMapping("/{specificationId}")
    @PreAuthorize("hasAuthority('product:shop:spu:specification:update')")
    public Result<SpecificationInfo> update(@PathVariable Long spuId, @PathVariable Long specificationId,
                                            @Valid @RequestBody UpdateSpecificationRequest request) {
        return Result.success(specificationAppService.update(
                SpecificationScopeFactory.requireShop(), spuId, specificationId, request));
    }

    @Operation(summary = "删除规格维度")
    @DeleteMapping("/{specificationId}")
    @PreAuthorize("hasAuthority('product:shop:spu:specification:delete')")
    public Result<Void> delete(@PathVariable Long spuId, @PathVariable Long specificationId) {
        specificationAppService.delete(SpecificationScopeFactory.requireShop(), spuId, specificationId);
        return Result.success();
    }

    @Operation(summary = "规格维度排序")
    @PutMapping("/sort")
    @PreAuthorize("hasAuthority('product:shop:spu:specification:sort')")
    public Result<Void> sort(@PathVariable Long spuId,
                             @Valid @RequestBody SortSpecificationsRequest request) {
        specificationAppService.sort(SpecificationScopeFactory.requireShop(), spuId, request);
        return Result.success();
    }

    @Operation(summary = "生成规格组合（笛卡尔积）")
    @PostMapping("/combinations")
    @PreAuthorize("hasAuthority('product:shop:spu:specification:list')")
    public Result<List<SpecCombination>> combinations(@PathVariable Long spuId) {
        return Result.success(skuSpecificationAppService.generateCombinations(
                SpecificationScopeFactory.requireShop(), spuId));
    }
}
