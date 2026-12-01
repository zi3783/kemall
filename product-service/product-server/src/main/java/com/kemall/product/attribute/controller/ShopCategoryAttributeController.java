package com.kemall.product.attribute.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.attribute.BindCategoryAttributeRequest;
import com.kemall.product.api.dto.attribute.CategoryAttributeInfo;
import com.kemall.product.api.dto.attribute.SortCategoryAttributeRequest;
import com.kemall.product.attribute.application.service.CategoryAttributeAppService;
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
 * 店铺分类属性模板接口。
 */
@RestController
@RequestMapping("/v1/shop/categories/{categoryId}/attributes")
@RequiredArgsConstructor
@Tag(name = "店铺分类属性模板")
public class ShopCategoryAttributeController {

    private final CategoryAttributeAppService categoryAttributeAppService;

    @Operation(summary = "店铺分类属性配置查询")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:category-attribute:list')")
    public Result<List<CategoryAttributeInfo>> list(@PathVariable Long categoryId) {
        return Result.success(categoryAttributeAppService.list(
                AttributeScopeFactory.requireShop(), categoryId));
    }

    @Operation(summary = "店铺分类关联属性（新增）")
    @PostMapping
    @PreAuthorize("hasAuthority('product:shop:category-attribute:create')")
    public Result<CategoryAttributeInfo> bind(@PathVariable Long categoryId,
                                              @Valid @RequestBody BindCategoryAttributeRequest request) {
        return Result.success(categoryAttributeAppService.bind(
                AttributeScopeFactory.requireShop(), categoryId, request));
    }

    @Operation(summary = "店铺分类移除属性")
    @DeleteMapping("/{attributeId}")
    @PreAuthorize("hasAuthority('product:shop:category-attribute:delete')")
    public Result<Void> unbind(@PathVariable Long categoryId, @PathVariable Long attributeId) {
        categoryAttributeAppService.unbind(AttributeScopeFactory.requireShop(), categoryId, attributeId);
        return Result.success();
    }

    @Operation(summary = "店铺分类属性排序")
    @PutMapping("/sort")
    @PreAuthorize("hasAuthority('product:shop:category-attribute:sort')")
    public Result<Void> sort(@PathVariable Long categoryId,
                             @Valid @RequestBody SortCategoryAttributeRequest request) {
        categoryAttributeAppService.sort(AttributeScopeFactory.requireShop(), categoryId, request);
        return Result.success();
    }
}
