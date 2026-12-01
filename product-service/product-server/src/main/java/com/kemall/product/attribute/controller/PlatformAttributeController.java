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
 * 平台属性定义管理接口（全局共享属性）。
 */
@RestController
@RequestMapping("/v1/platform/attributes")
@RequiredArgsConstructor
@Tag(name = "平台属性定义")
public class PlatformAttributeController {

    private final AttributeAppService attributeAppService;

    @Operation(summary = "平台属性分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:platform:attribute:list')")
    public Result<PageResult<AttributeInfo>> page(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer inputType,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(attributeAppService.page(
                AttributeScopeFactory.requirePlatform(), status, inputType, keyword, page, size));
    }

    @Operation(summary = "平台属性详情")
    @GetMapping("/{attributeId}")
    @PreAuthorize("hasAuthority('product:platform:attribute:read')")
    public Result<AttributeInfo> get(@PathVariable Long attributeId) {
        return Result.success(attributeAppService.get(
                AttributeScopeFactory.requirePlatform(), attributeId));
    }

    @Operation(summary = "新增平台属性")
    @PostMapping
    @PreAuthorize("hasAuthority('product:platform:attribute:create')")
    public Result<AttributeInfo> create(@Valid @RequestBody CreateAttributeRequest request) {
        return Result.success(attributeAppService.create(
                AttributeScopeFactory.requirePlatform(), request));
    }

    @Operation(summary = "修改平台属性")
    @PutMapping("/{attributeId}")
    @PreAuthorize("hasAuthority('product:platform:attribute:update')")
    public Result<AttributeInfo> update(@PathVariable Long attributeId,
                                        @Valid @RequestBody UpdateAttributeRequest request) {
        return Result.success(attributeAppService.update(
                AttributeScopeFactory.requirePlatform(), attributeId, request));
    }

    @Operation(summary = "删除平台属性")
    @DeleteMapping("/{attributeId}")
    @PreAuthorize("hasAuthority('product:platform:attribute:delete')")
    public Result<Void> delete(@PathVariable Long attributeId) {
        attributeAppService.delete(AttributeScopeFactory.requirePlatform(), attributeId);
        return Result.success();
    }

    @Operation(summary = "平台属性启用/禁用")
    @PatchMapping("/{attributeId}/status")
    @PreAuthorize("hasAuthority('product:platform:attribute:status')")
    public Result<Void> changeStatus(@PathVariable Long attributeId,
                                     @Valid @RequestBody UpdateAttributeStatusRequest request) {
        attributeAppService.changeStatus(
                AttributeScopeFactory.requirePlatform(), attributeId, request.getStatus());
        return Result.success();
    }
}
