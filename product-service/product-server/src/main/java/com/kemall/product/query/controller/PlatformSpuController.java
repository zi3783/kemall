package com.kemall.product.query.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.query.PlatformSpuDetailInfo;
import com.kemall.product.api.dto.query.PlatformSpuInfo;
import com.kemall.product.query.application.service.SpuQueryAppService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * 平台后台商品查询接口。
 */
@RestController
@RequestMapping("/v1/platform/spus")
@RequiredArgsConstructor
@Tag(name = "平台商品查询")
public class PlatformSpuController {

    private final SpuQueryAppService spuQueryAppService;

    @Operation(summary = "全平台商品分页列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:platform:spu:list')")
    public Result<PageResult<PlatformSpuInfo>> page(
            @RequestParam(required = false) Long tenantId,
            @RequestParam(required = false) Long shopId,
            @RequestParam(required = false) String keyword,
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
        return Result.success(spuQueryAppService.platformPage(tenantId, shopId, keyword, skuCode, status,
                brandId, categoryId, createdFrom, createdTo, updatedFrom, updatedTo, sortBy, sortDir, page, size));
    }

    @Operation(summary = "平台商品详情")
    @GetMapping("/{spuId}")
    @PreAuthorize("hasAuthority('product:platform:spu:read')")
    public Result<PlatformSpuDetailInfo> get(@PathVariable Long spuId) {
        return Result.success(spuQueryAppService.platformGet(spuId));
    }
}
