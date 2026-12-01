package com.kemall.product.attribute.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.attribute.SaveSpuAttributeValuesRequest;
import com.kemall.product.api.dto.attribute.SpuAttributeValueInfo;
import com.kemall.product.api.dto.attribute.SpuAttributeValueItem;
import com.kemall.product.api.dto.attribute.UpdateSpuAttributeValueRequest;
import com.kemall.product.attribute.application.service.SpuAttributeValueAppService;
import com.kemall.product.attribute.application.support.AttributeScopeFactory;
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
 * 店铺 SPU 属性值接口（按 tenantId + shopId 隔离）。
 */
@RestController
@RequestMapping("/v1/shop/spus/{spuId}/attributes")
@RequiredArgsConstructor
@Tag(name = "SPU 属性值")
public class ShopSpuAttributeValueController {

    private final SpuAttributeValueAppService spuAttributeValueAppService;

    @Operation(summary = "SPU 属性值查询")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:spu:attribute:list')")
    public Result<List<SpuAttributeValueInfo>> list(@PathVariable Long spuId) {
        return Result.success(spuAttributeValueAppService.list(
                AttributeScopeFactory.requireShop(), spuId));
    }

    @Operation(summary = "SPU 属性值新增")
    @PostMapping
    @PreAuthorize("hasAuthority('product:shop:spu:attribute:create')")
    public Result<SpuAttributeValueInfo> create(@PathVariable Long spuId,
                                                @Valid @RequestBody SpuAttributeValueItem request) {
        return Result.success(spuAttributeValueAppService.create(
                AttributeScopeFactory.requireShop(), spuId, request));
    }

    @Operation(summary = "SPU 属性值修改")
    @PutMapping("/{attributeId}")
    @PreAuthorize("hasAuthority('product:shop:spu:attribute:update')")
    public Result<SpuAttributeValueInfo> update(@PathVariable Long spuId,
                                                @PathVariable Long attributeId,
                                                @Valid @RequestBody UpdateSpuAttributeValueRequest request) {
        return Result.success(spuAttributeValueAppService.update(
                AttributeScopeFactory.requireShop(), spuId, attributeId, request.getValue()));
    }

    @Operation(summary = "SPU 属性值删除")
    @DeleteMapping("/{attributeId}")
    @PreAuthorize("hasAuthority('product:shop:spu:attribute:delete')")
    public Result<Void> delete(@PathVariable Long spuId, @PathVariable Long attributeId) {
        spuAttributeValueAppService.delete(AttributeScopeFactory.requireShop(), spuId, attributeId);
        return Result.success();
    }

    @Operation(summary = "SPU 属性值批量保存")
    @PutMapping("/batch")
    @PreAuthorize("hasAuthority('product:shop:spu:attribute:batch')")
    public Result<List<SpuAttributeValueInfo>> batchSave(@PathVariable Long spuId,
                                                         @Valid @RequestBody SaveSpuAttributeValuesRequest request) {
        return Result.success(spuAttributeValueAppService.batchSave(
                AttributeScopeFactory.requireShop(), spuId, request));
    }
}
