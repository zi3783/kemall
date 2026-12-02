package com.kemall.product.spu.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.spu.SortSpuCategoryRequest;
import com.kemall.product.api.dto.spu.SpuCategoryBindRequest;
import com.kemall.product.api.dto.spu.SpuCategoryInfo;
import com.kemall.product.spu.application.service.SpuCategoryAppService;
import com.kemall.product.spu.application.support.SpuScopeFactory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 店铺 SPU 分类关联接口。
 */
@RestController
@RequestMapping("/v1/shop/spus/{spuId}/categories")
@RequiredArgsConstructor
@Tag(name = "SPU 分类关联")
public class ShopSpuCategoryController {

    private final SpuCategoryAppService spuCategoryAppService;

    @Operation(summary = "SPU 分类关联查询")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:spu:category:list')")
    public Result<List<SpuCategoryInfo>> list(@PathVariable Long spuId) {
        return Result.success(spuCategoryAppService.list(SpuScopeFactory.requireShop(), spuId));
    }

    @Operation(summary = "SPU 分类关联批量保存（整体覆盖）")
    @PutMapping
    @PreAuthorize("hasAuthority('product:shop:spu:category:save')")
    public Result<List<SpuCategoryInfo>> save(@PathVariable Long spuId,
                                              @Valid @RequestBody SpuCategoryBindRequest request) {
        return Result.success(spuCategoryAppService.save(SpuScopeFactory.requireShop(), spuId, request));
    }

    @Operation(summary = "移除 SPU 分类关联")
    @DeleteMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('product:shop:spu:category:remove')")
    public Result<Void> remove(@PathVariable Long spuId, @PathVariable Long categoryId) {
        spuCategoryAppService.remove(SpuScopeFactory.requireShop(), spuId, categoryId);
        return Result.success();
    }

    @Operation(summary = "SPU 分类关联排序")
    @PutMapping("/sort")
    @PreAuthorize("hasAuthority('product:shop:spu:category:sort')")
    public Result<Void> sort(@PathVariable Long spuId, @Valid @RequestBody SortSpuCategoryRequest request) {
        spuCategoryAppService.sort(SpuScopeFactory.requireShop(), spuId, request);
        return Result.success();
    }
}
