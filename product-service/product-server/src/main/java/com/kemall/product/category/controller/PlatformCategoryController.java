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
 * 平台分类管理接口。
 */
@RestController
@RequestMapping("/v1/platform/categories")
@RequiredArgsConstructor
@Tag(name = "平台分类管理")
public class PlatformCategoryController {

    private final CategoryAppService categoryAppService;

    @Operation(summary = "平台分类分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:platform:category:list')")
    public Result<PageResult<CategoryInfo>> page(
            @RequestParam(required = false) Long parentId,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(categoryAppService.page(
                CategoryScopeFactory.requirePlatform(), parentId, status, keyword, page, size));
    }

    @Operation(summary = "平台分类树")
    @GetMapping("/tree")
    @PreAuthorize("hasAuthority('product:platform:category:list')")
    public Result<List<CategoryTreeInfo>> tree(@RequestParam(required = false) Integer status) {
        return Result.success(categoryAppService.tree(CategoryScopeFactory.requirePlatform(), status));
    }

    @Operation(summary = "平台分类详情")
    @GetMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('product:platform:category:read')")
    public Result<CategoryInfo> get(@PathVariable Long categoryId) {
        return Result.success(categoryAppService.get(CategoryScopeFactory.requirePlatform(), categoryId));
    }

    @Operation(summary = "新增平台分类")
    @PostMapping
    @PreAuthorize("hasAuthority('product:platform:category:create')")
    public Result<CategoryInfo> create(@Valid @RequestBody CreateCategoryRequest request) {
        return Result.success(categoryAppService.create(CategoryScopeFactory.requirePlatform(), request));
    }

    @Operation(summary = "修改平台分类")
    @PutMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('product:platform:category:update')")
    public Result<CategoryInfo> update(@PathVariable Long categoryId,
                                       @Valid @RequestBody UpdateCategoryRequest request) {
        return Result.success(categoryAppService.update(
                CategoryScopeFactory.requirePlatform(), categoryId, request));
    }

    @Operation(summary = "删除平台分类")
    @DeleteMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('product:platform:category:delete')")
    public Result<Void> delete(@PathVariable Long categoryId) {
        categoryAppService.delete(CategoryScopeFactory.requirePlatform(), categoryId);
        return Result.success();
    }

    @Operation(summary = "平台分类启用/禁用")
    @PatchMapping("/{categoryId}/status")
    @PreAuthorize("hasAuthority('product:platform:category:status')")
    public Result<Void> changeStatus(@PathVariable Long categoryId,
                                     @Valid @RequestBody UpdateCategoryStatusRequest request) {
        categoryAppService.changeStatus(
                CategoryScopeFactory.requirePlatform(), categoryId, request.getStatus());
        return Result.success();
    }

    @Operation(summary = "平台分类批量排序")
    @PutMapping("/sort")
    @PreAuthorize("hasAuthority('product:platform:category:sort')")
    public Result<Void> sort(@Valid @RequestBody SortCategoryRequest request) {
        categoryAppService.sort(CategoryScopeFactory.requirePlatform(), request);
        return Result.success();
    }
}
