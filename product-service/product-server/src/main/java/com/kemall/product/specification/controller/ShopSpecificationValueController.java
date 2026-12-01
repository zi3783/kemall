package com.kemall.product.specification.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.specification.CreateSpecificationValueRequest;
import com.kemall.product.api.dto.specification.SortSpecificationsRequest;
import com.kemall.product.api.dto.specification.SpecificationValueInfo;
import com.kemall.product.api.dto.specification.UpdateSpecificationValueRequest;
import com.kemall.product.specification.application.service.SpecificationValueAppService;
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
 * 店铺 SPU 规格值接口。
 */
@RestController
@RequestMapping("/v1/shop/spus/{spuId}/specifications/{specificationId}/values")
@RequiredArgsConstructor
@Tag(name = "SPU 规格值")
public class ShopSpecificationValueController {

    private final SpecificationValueAppService specificationValueAppService;

    @Operation(summary = "规格值列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:spu:spec-value:list')")
    public Result<List<SpecificationValueInfo>> list(@PathVariable Long spuId,
                                                     @PathVariable Long specificationId) {
        return Result.success(specificationValueAppService.list(
                SpecificationScopeFactory.requireShop(), spuId, specificationId));
    }

    @Operation(summary = "新增规格值")
    @PostMapping
    @PreAuthorize("hasAuthority('product:shop:spu:spec-value:create')")
    public Result<SpecificationValueInfo> create(@PathVariable Long spuId,
                                                 @PathVariable Long specificationId,
                                                 @Valid @RequestBody CreateSpecificationValueRequest request) {
        return Result.success(specificationValueAppService.create(
                SpecificationScopeFactory.requireShop(), spuId, specificationId, request));
    }

    @Operation(summary = "修改规格值")
    @PutMapping("/{valueId}")
    @PreAuthorize("hasAuthority('product:shop:spu:spec-value:update')")
    public Result<SpecificationValueInfo> update(@PathVariable Long spuId,
                                                 @PathVariable Long specificationId,
                                                 @PathVariable Long valueId,
                                                 @Valid @RequestBody UpdateSpecificationValueRequest request) {
        return Result.success(specificationValueAppService.update(
                SpecificationScopeFactory.requireShop(), spuId, specificationId, valueId, request));
    }

    @Operation(summary = "删除规格值")
    @DeleteMapping("/{valueId}")
    @PreAuthorize("hasAuthority('product:shop:spu:spec-value:delete')")
    public Result<Void> delete(@PathVariable Long spuId,
                               @PathVariable Long specificationId,
                               @PathVariable Long valueId) {
        specificationValueAppService.delete(
                SpecificationScopeFactory.requireShop(), spuId, specificationId, valueId);
        return Result.success();
    }

    @Operation(summary = "规格值排序")
    @PutMapping("/sort")
    @PreAuthorize("hasAuthority('product:shop:spu:spec-value:sort')")
    public Result<Void> sort(@PathVariable Long spuId,
                             @PathVariable Long specificationId,
                             @Valid @RequestBody SortSpecificationsRequest request) {
        specificationValueAppService.sort(
                SpecificationScopeFactory.requireShop(), spuId, specificationId, request);
        return Result.success();
    }
}
