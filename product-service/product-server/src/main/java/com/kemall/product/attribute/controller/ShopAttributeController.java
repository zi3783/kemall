package com.kemall.product.attribute.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.attribute.AttributeInfo;
import com.kemall.product.api.dto.attribute.CreateAttributeRequest;
import com.kemall.product.api.dto.attribute.UpdateAttributeRequest;
import com.kemall.product.api.dto.attribute.UpdateAttributeStatusRequest;
import com.kemall.product.attribute.application.service.AttributeAppService;
import com.kemall.product.attribute.application.support.AttributeScopeFactory;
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
 * 店铺属性接口。
 *
 * <p>列表/详情返回店铺可用属性（平台属性 ∪ 本店铺属性），平台属性只读；
 * 写操作仅作用于本店铺属性。</p>
 */
@RestController
@RequestMapping("/v1/shop/attributes")
@RequiredArgsConstructor
@Tag(name = "店铺属性定义")
public class ShopAttributeController {

    private final AttributeAppService attributeAppService;

    @Operation(summary = "店铺可用属性列表（含平台属性，只读）")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:attribute:list')")
    public Result<PageResult<AttributeInfo>> page(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer inputType,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(attributeAppService.usablePage(
                AttributeScopeFactory.requireShop(), status, inputType, keyword, page, size));
    }

    @Operation(summary = "店铺可用属性详情")
    @GetMapping("/{attributeId}")
    @PreAuthorize("hasAuthority('product:shop:attribute:read')")
    public Result<AttributeInfo> get(@PathVariable Long attributeId) {
        return Result.success(attributeAppService.usableGet(
                AttributeScopeFactory.requireShop(), attributeId));
    }

    @Operation(summary = "新增店铺属性")
    @PostMapping
    @PreAuthorize("hasAuthority('product:shop:attribute:create')")
    public Result<AttributeInfo> create(@Valid @RequestBody CreateAttributeRequest request) {
        return Result.success(attributeAppService.create(
                AttributeScopeFactory.requireShop().toManagement(), request));
    }

    @Operation(summary = "修改店铺属性")
    @PutMapping("/{attributeId}")
    @PreAuthorize("hasAuthority('product:shop:attribute:update')")
    public Result<AttributeInfo> update(@PathVariable Long attributeId,
                                        @Valid @RequestBody UpdateAttributeRequest request) {
        return Result.success(attributeAppService.update(
                AttributeScopeFactory.requireShop().toManagement(), attributeId, request));
    }

    @Operation(summary = "删除店铺属性")
    @DeleteMapping("/{attributeId}")
    @PreAuthorize("hasAuthority('product:shop:attribute:delete')")
    public Result<Void> delete(@PathVariable Long attributeId) {
        attributeAppService.delete(AttributeScopeFactory.requireShop().toManagement(), attributeId);
        return Result.success();
    }

    @Operation(summary = "店铺属性启用/禁用")
    @PatchMapping("/{attributeId}/status")
    @PreAuthorize("hasAuthority('product:shop:attribute:status')")
    public Result<Void> changeStatus(@PathVariable Long attributeId,
                                     @Valid @RequestBody UpdateAttributeStatusRequest request) {
        attributeAppService.changeStatus(
                AttributeScopeFactory.requireShop().toManagement(), attributeId, request.getStatus());
        return Result.success();
    }
}
