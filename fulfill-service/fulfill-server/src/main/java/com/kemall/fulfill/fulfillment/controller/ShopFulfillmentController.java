package com.kemall.fulfill.fulfillment.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.WorkspaceContexts;
import com.kemall.fulfill.fulfillment.application.service.FulfillmentQueryAppService;
import com.kemall.fulfill.fulfillment.controller.dto.FulfillmentDetailResp;
import com.kemall.fulfill.fulfillment.controller.dto.FulfillmentSummaryResp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 店铺端履约接口（强制店铺工作空间 + 店铺级权限码）。
 */
@Tag(name = "店铺端履约")
@RestController
@RequestMapping("/v1/fulfill/shop")
@RequiredArgsConstructor
public class ShopFulfillmentController {

    private final FulfillmentQueryAppService fulfillmentQueryAppService;

    @Operation(summary = "店铺履约单列表（可按状态筛选）")
    @GetMapping("/fulfillments")
    @PreAuthorize("hasAuthority('fulfill:shop:fulfillment:list')")
    public Result<PageResult<FulfillmentSummaryResp>> pageFulfillments(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer pageNo,
            @RequestParam(required = false) Integer pageSize) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(fulfillmentQueryAppService.pageShopFulfillments(
                shop.tenantId(), shop.shopId(), status, pageNo, pageSize));
    }

    @Operation(summary = "店铺履约单详情（含明细与收货地址快照）")
    @GetMapping("/fulfillments/{fulfillmentNo}")
    @PreAuthorize("hasAuthority('fulfill:shop:fulfillment:detail')")
    public Result<FulfillmentDetailResp> fulfillmentDetail(@PathVariable String fulfillmentNo) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(fulfillmentQueryAppService.shopDetail(
                shop.tenantId(), shop.shopId(), fulfillmentNo));
    }
}
