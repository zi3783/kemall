package com.kemall.product.sku.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.sku.CreateSkuRequest;
import com.kemall.product.api.dto.sku.SkuInfo;
import com.kemall.product.api.dto.sku.UpdateSkuRequest;
import com.kemall.product.sku.application.service.SkuAppService;
import com.kemall.product.sku.application.support.SkuScopeFactory;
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

import java.util.List;

/**
 * 店铺 SKU 接口。
 */
@RestController
@RequestMapping("/v1/shop/spus/{spuId}/skus")
@RequiredArgsConstructor
@Tag(name = "SKU 销售单元")
public class ShopSkuController {

    private final SkuAppService skuAppService;

    @Operation(summary = "SKU 列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:spu:sku:list')")
    public Result<List<SkuInfo>> list(@PathVariable Long spuId,
                                      @RequestParam(required = false) Integer status,
                                      @RequestParam(required = false) String keyword) {
        return Result.success(skuAppService.list(SkuScopeFactory.requireShop(), spuId, status, keyword));
    }

    @Operation(summary = "SKU 详情")
    @GetMapping("/{skuId}")
    @PreAuthorize("hasAuthority('product:shop:spu:sku:read')")
    public Result<SkuInfo> get(@PathVariable Long spuId, @PathVariable Long skuId) {
        return Result.success(skuAppService.get(SkuScopeFactory.requireShop(), spuId, skuId));
    }

    @Operation(summary = "新增 SKU")
    @PostMapping
    @PreAuthorize("hasAuthority('product:shop:spu:sku:create')")
    public Result<SkuInfo> create(@PathVariable Long spuId, @Valid @RequestBody CreateSkuRequest request) {
        return Result.success(skuAppService.create(SkuScopeFactory.requireShop(), spuId, request));
    }

    @Operation(summary = "修改 SKU")
    @PutMapping("/{skuId}")
    @PreAuthorize("hasAuthority('product:shop:spu:sku:update')")
    public Result<SkuInfo> update(@PathVariable Long spuId, @PathVariable Long skuId,
                                  @Valid @RequestBody UpdateSkuRequest request) {
        return Result.success(skuAppService.update(SkuScopeFactory.requireShop(), spuId, skuId, request));
    }

    @Operation(summary = "删除 SKU")
    @DeleteMapping("/{skuId}")
    @PreAuthorize("hasAuthority('product:shop:spu:sku:delete')")
    public Result<Void> delete(@PathVariable Long spuId, @PathVariable Long skuId) {
        skuAppService.delete(SkuScopeFactory.requireShop(), spuId, skuId);
        return Result.success();
    }

    @Operation(summary = "启用/禁用 SKU")
    @PatchMapping("/{skuId}/status")
    @PreAuthorize("hasAuthority('product:shop:spu:sku:status')")
    public Result<SkuInfo> changeStatus(@PathVariable Long spuId, @PathVariable Long skuId,
                                        @RequestParam Integer status) {
        return Result.success(skuAppService.changeStatus(SkuScopeFactory.requireShop(), spuId, skuId, status));
    }
}
