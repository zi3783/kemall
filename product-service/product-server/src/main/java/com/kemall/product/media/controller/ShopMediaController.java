package com.kemall.product.media.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.media.CreateMediaRequest;
import com.kemall.product.api.dto.media.MediaInfo;
import com.kemall.product.api.dto.media.SortMediaRequest;
import com.kemall.product.api.dto.media.UpdateMediaRequest;
import com.kemall.product.media.application.service.MediaAppService;
import com.kemall.product.media.application.support.MediaScopeFactory;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 店铺 SPU 媒体接口（主图/轮播图/详情/SKU 图/视频）。
 */
@RestController
@RequestMapping("/v1/shop/spus/{spuId}/media")
@RequiredArgsConstructor
@Tag(name = "SPU 商品媒体")
public class ShopMediaController {

    private final MediaAppService mediaAppService;

    @Operation(summary = "媒体列表")
    @GetMapping
    @PreAuthorize("hasAuthority('product:shop:spu:media:list')")
    public Result<List<MediaInfo>> list(@PathVariable Long spuId,
                                        @RequestParam(required = false) Integer mediaUsage,
                                        @RequestParam(required = false) Integer mediaType) {
        return Result.success(mediaAppService.list(
                MediaScopeFactory.requireShop(), spuId, mediaUsage, mediaType));
    }

    @Operation(summary = "媒体详情")
    @GetMapping("/{mediaId}")
    @PreAuthorize("hasAuthority('product:shop:spu:media:read')")
    public Result<MediaInfo> get(@PathVariable Long spuId, @PathVariable Long mediaId) {
        return Result.success(mediaAppService.get(MediaScopeFactory.requireShop(), spuId, mediaId));
    }

    @Operation(summary = "新增媒体")
    @PostMapping
    @PreAuthorize("hasAuthority('product:shop:spu:media:create')")
    public Result<MediaInfo> create(@PathVariable Long spuId,
                                    @Valid @RequestBody CreateMediaRequest request) {
        return Result.success(mediaAppService.create(
                MediaScopeFactory.requireShop(), spuId, request));
    }

    @Operation(summary = "修改媒体")
    @PutMapping("/{mediaId}")
    @PreAuthorize("hasAuthority('product:shop:spu:media:update')")
    public Result<MediaInfo> update(@PathVariable Long spuId, @PathVariable Long mediaId,
                                    @Valid @RequestBody UpdateMediaRequest request) {
        return Result.success(mediaAppService.update(
                MediaScopeFactory.requireShop(), spuId, mediaId, request));
    }

    @Operation(summary = "删除媒体")
    @DeleteMapping("/{mediaId}")
    @PreAuthorize("hasAuthority('product:shop:spu:media:delete')")
    public Result<Void> delete(@PathVariable Long spuId, @PathVariable Long mediaId) {
        mediaAppService.delete(MediaScopeFactory.requireShop(), spuId, mediaId);
        return Result.success();
    }

    @Operation(summary = "媒体排序")
    @PutMapping("/sort")
    @PreAuthorize("hasAuthority('product:shop:spu:media:sort')")
    public Result<Void> sort(@PathVariable Long spuId, @Valid @RequestBody SortMediaRequest request) {
        mediaAppService.sort(MediaScopeFactory.requireShop(), spuId, request);
        return Result.success();
    }
}
