package com.kemall.search.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.search.api.dto.SearchProductItem;
import com.kemall.search.api.dto.SuggestItem;
import com.kemall.search.application.service.ProductSearchService;
import com.kemall.search.application.service.SuggestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 消费者搜索接口（匿名，白名单）。
 */
@RestController
@RequestMapping("/v1/search")
@RequiredArgsConstructor
@Tag(name = "消费者搜索")
public class SearchController {

    private final ProductSearchService productSearchService;

    private final SuggestService suggestService;

    @Operation(summary = "商品搜索")
    @GetMapping("/products")
    public Result<PageResult<SearchProductItem>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam Long tenantId,
            @RequestParam Long shopId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long brandId,
            @RequestParam(required = false) Long minPrice,
            @RequestParam(required = false) Long maxPrice,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String sortDir,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(productSearchService.search(keyword, tenantId, shopId,
                categoryId, brandId, minPrice, maxPrice, sortBy, sortDir, page, size));
    }

    @Operation(summary = "搜索补全")
    @GetMapping("/suggest")
    public Result<List<SuggestItem>> suggest(@RequestParam String prefix,
                                             @RequestParam Long shopId,
                                             @RequestParam(required = false) Long tenantId) {
        return Result.success(suggestService.suggest(prefix, shopId, tenantId));
    }
}
