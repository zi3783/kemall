package com.kemall.product.consumer.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.product.api.dto.consumer.ConsumerCategoryTreeInfo;
import com.kemall.product.api.dto.consumer.ConsumerSkuInfo;
import com.kemall.product.api.dto.consumer.ConsumerSpuDetailInfo;
import com.kemall.product.consumer.application.service.ConsumerProductQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 消费者商品查询接口（匿名，白名单）。
 */
@RestController
@RequestMapping("/v1/products")
@RequiredArgsConstructor
@Tag(name = "消费者商品")
public class ConsumerProductController {

    private final ConsumerProductQueryService consumerProductQueryService;

    @Operation(summary = "商品详情（含富文本）")
    @GetMapping("/{spuId}")
    public Result<ConsumerSpuDetailInfo> detail(@PathVariable Long spuId) {
        return Result.success(consumerProductQueryService.detail(spuId));
    }

    @Operation(summary = "商品 SKU 列表")
    @GetMapping("/{spuId}/skus")
    public Result<List<ConsumerSkuInfo>> skus(@PathVariable Long spuId) {
        return Result.success(consumerProductQueryService.skus(spuId));
    }

    @Operation(summary = "平台分类树")
    @GetMapping("/categories/tree")
    public Result<List<ConsumerCategoryTreeInfo>> categoryTree() {
        return Result.success(consumerProductQueryService.categoryTree());
    }
}
