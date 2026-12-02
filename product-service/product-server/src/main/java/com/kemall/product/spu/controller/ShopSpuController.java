package com.kemall.product.spu.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.spu.CreateSpuRequest;
import com.kemall.product.api.dto.spu.PublishCheckResult;
import com.kemall.product.api.dto.spu.SpuInfo;
import com.kemall.product.api.dto.spu.UpdateSpuRequest;
import com.kemall.product.query.application.service.SpuQueryAppService;
import com.kemall.product.spu.application.service.SpuAppService;
import com.kemall.product.spu.application.support.SpuScopeFactory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * 店铺 SPU 商品主体接口。
 */
@RestController
@RequestMapping("/v1/shop/spus")
@RequiredArgsConstructor
@Tag(name = "SPU 商品主体")
public class ShopSpuController {

    private final SpuAppService spuAppService;

    private final SpuQueryAppService spuQueryAppService;

    @Operation(summary = "SPU 分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:spu:list')")
    public Result<PageResult<SpuInfo>> page(@RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String skuCode,
                                            @RequestParam(required = false) Integer status,
                                            @RequestParam(required = false) Long brandId,
                                            @RequestParam(required = false) Long categoryId,
                                            @RequestParam(required = false)
                                            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdFrom,
                                            @RequestParam(required = false)
                                            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdTo,
                                            @RequestParam(required = false)
                                            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime updatedFrom,
                                            @RequestParam(required = false)
                                            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime updatedTo,
                                            @RequestParam(required = false) String sortBy,
                                            @RequestParam(required = false) String sortDir,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return Result.success(spuQueryAppService.shopPage(SpuScopeFactory.requireShop(),
                keyword, skuCode, status, brandId, categoryId,
                createdFrom, createdTo, updatedFrom, updatedTo, sortBy, sortDir, page, size));
    }

    @Operation(summary = "SPU 详情")
    @GetMapping("/{spuId}")
    @PreAuthorize("hasAuthority('product:shop:spu:read')")
    public Result<SpuInfo> get(@PathVariable Long spuId) {
        return Result.success(spuAppService.get(SpuScopeFactory.requireShop(), spuId));
    }

    @Operation(summary = "新增 SPU（草稿）")
    @PostMapping
    @PreAuthorize("hasAuthority('product:shop:spu:create')")
    public Result<SpuInfo> create(@Valid @RequestBody CreateSpuRequest request) {
        return Result.success(spuAppService.create(SpuScopeFactory.requireShop(), request));
    }

    @Operation(summary = "修改 SPU（乐观锁）")
    @PutMapping("/{spuId}")
    @PreAuthorize("hasAuthority('product:shop:spu:update')")
    public Result<SpuInfo> update(@PathVariable Long spuId, @Valid @RequestBody UpdateSpuRequest request) {
        return Result.success(spuAppService.update(SpuScopeFactory.requireShop(), spuId, request));
    }

    @Operation(summary = "删除 SPU")
    @DeleteMapping("/{spuId}")
    @PreAuthorize("hasAuthority('product:shop:spu:delete')")
    public Result<Void> delete(@PathVariable Long spuId) {
        spuAppService.delete(SpuScopeFactory.requireShop(), spuId);
        return Result.success();
    }

    @Operation(summary = "商品上架 / 重新上架")
    @PostMapping("/{spuId}/on-shelf")
    @PreAuthorize("hasAuthority('product:shop:spu:on-shelf')")
    public Result<SpuInfo> onShelf(@PathVariable Long spuId) {
        return Result.success(spuAppService.onShelf(SpuScopeFactory.requireShop(), spuId));
    }

    @Operation(summary = "商品下架")
    @PostMapping("/{spuId}/off-shelf")
    @PreAuthorize("hasAuthority('product:shop:spu:off-shelf')")
    public Result<SpuInfo> offShelf(@PathVariable Long spuId) {
        return Result.success(spuAppService.offShelf(SpuScopeFactory.requireShop(), spuId));
    }

    @Operation(summary = "发布前完整性校验")
    @PostMapping("/{spuId}/publish-check")
    @PreAuthorize("hasAuthority('product:shop:spu:read')")
    public Result<PublishCheckResult> publishCheck(@PathVariable Long spuId) {
        return Result.success(spuAppService.publishCheck(SpuScopeFactory.requireShop(), spuId));
    }
}
