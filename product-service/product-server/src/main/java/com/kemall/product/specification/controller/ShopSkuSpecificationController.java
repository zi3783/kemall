package com.kemall.product.specification.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.specification.BindSkuSpecificationsRequest;
import com.kemall.product.api.dto.specification.SkuSpecificationInfo;
import com.kemall.product.specification.application.service.SkuSpecificationAppService;
import com.kemall.product.specification.application.support.SpecificationScopeFactory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 店铺 SKU 规格绑定接口。
 */
@RestController
@RequestMapping("/v1/shop/spus/{spuId}/skus/{skuId}/specifications")
@RequiredArgsConstructor
@Tag(name = "SKU 规格绑定")
public class ShopSkuSpecificationController {

    private final SkuSpecificationAppService skuSpecificationAppService;

    @Operation(summary = "SKU 规格查询")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:spu:sku-spec:list')")
    public Result<SkuSpecificationInfo> query(@PathVariable Long spuId, @PathVariable Long skuId) {
        return Result.success(skuSpecificationAppService.query(
                SpecificationScopeFactory.requireShop(), spuId, skuId));
    }

    @Operation(summary = "SKU 规格绑定（整体覆盖）")
    @PutMapping
    @PreAuthorize("hasAuthority('product:shop:spu:sku-spec:bind')")
    public Result<SkuSpecificationInfo> bind(@PathVariable Long spuId,
                                             @PathVariable Long skuId,
                                             @Valid @RequestBody BindSkuSpecificationsRequest request) {
        return Result.success(skuSpecificationAppService.bind(
                SpecificationScopeFactory.requireShop(), spuId, skuId, request));
    }
}
