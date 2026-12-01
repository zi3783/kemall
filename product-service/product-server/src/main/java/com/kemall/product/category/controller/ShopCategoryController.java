package com.kemall.product.category.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.category.CategoryInfo;
import com.kemall.product.api.dto.category.CategoryTreeInfo;
import com.kemall.product.api.dto.category.CreateCategoryRequest;
import com.kemall.product.api.dto.category.SortCategoryRequest;
import com.kemall.product.api.dto.category.UpdateCategoryRequest;
import com.kemall.product.api.dto.category.UpdateCategoryStatusRequest;
import com.kemall.product.category.application.service.CategoryAppService;
import com.kemall.product.category.application.support.CategoryScopeFactory;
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
 * 商家分类管理接口（按 JWT 中的 tenantId + shopId 做数据隔离）。
 */
@RestController
@RequestMapping("/v1/shop/categories")
@RequiredArgsConstructor
@Tag(name = "商家分类管理")
public class ShopCategoryController {

    private final CategoryAppService categoryAppService;

    @Operation(summary = "商家分类分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:category:list')")
    public Result<PageResult<CategoryInfo>> page(
            @RequestParam(required = false) Long parentId,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(categoryAppService.page(
                CategoryScopeFactory.requireShop(), parentId, status, keyword, page, size));
    }

    @Operation(summary = "商家分类树")
    @GetMapping("/tree")
    @PreAuthorize("hasAuthority('product:shop:category:list')")
    public Result<List<CategoryTreeInfo>> tree(@RequestParam(required = false) Integer status) {
        return Result.success(categoryAppService.tree(CategoryScopeFactory.requireShop(), status));
    }

    @Operation(summary = "商家分类详情")
    @GetMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('product:shop:category:read')")
    public Result<CategoryInfo> get(@PathVariable Long categoryId) {
        return Result.success(categoryAppService.get(CategoryScopeFactory.requireShop(), categoryId));
    }

    @Operation(summary = "新增商家分类")
    @PostMapping
    @PreAuthorize("hasAuthority('product:shop:category:create')")
    public Result<CategoryInfo> create(@Valid @RequestBody CreateCategoryRequest request) {
        return Result.success(categoryAppService.create(CategoryScopeFactory.requireShop(), request));
    }

    @Operation(summary = "修改商家分类")
    @PutMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('product:shop:category:update')")
    public Result<CategoryInfo> update(@PathVariable Long categoryId,
                                       @Valid @RequestBody UpdateCategoryRequest request) {
        return Result.success(categoryAppService.update(
                CategoryScopeFactory.requireShop(), categoryId, request));
    }

    @Operation(summary = "删除商家分类")
    @DeleteMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('product:shop:category:delete')")
    public Result<Void> delete(@PathVariable Long categoryId) {
        categoryAppService.delete(CategoryScopeFactory.requireShop(), categoryId);
        return Result.success();
    }

    @Operation(summary = "商家分类启用/禁用")
    @PatchMapping("/{categoryId}/status")
    @PreAuthorize("hasAuthority('product:shop:category:status')")
    public Result<Void> changeStatus(@PathVariable Long categoryId,
                                     @Valid @RequestBody UpdateCategoryStatusRequest request) {
        categoryAppService.changeStatus(
                CategoryScopeFactory.requireShop(), categoryId, request.getStatus());
        return Result.success();
    }

    @Operation(summary = "商家分类批量排序")
    @PutMapping("/sort")
    @PreAuthorize("hasAuthority('product:shop:category:sort')")
    public Result<Void> sort(@Valid @RequestBody SortCategoryRequest request) {
        categoryAppService.sort(CategoryScopeFactory.requireShop(), request);
        return Result.success();
    }
}
