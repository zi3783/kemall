package com.kemall.aftersale.aftersale.controller;

import com.kemall.aftersale.aftersale.application.service.AftersaleQueryAppService;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleDetailResp;
import com.kemall.aftersale.aftersale.controller.dto.AftersalePageResp;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import com.kemall.common.security.context.WorkspaceContexts;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 店铺端售后查询接口（列表 / 详情 / 进度日志，强制店铺工作空间 + 店铺级权限码）。
 */
@Tag(name = "店铺端售后查询")
@RestController
@RequestMapping("/v1/aftersale/shop/orders")
@RequiredArgsConstructor
public class ShopAftersaleQueryController {

    private final AftersaleQueryAppService aftersaleQueryAppService;

    @Operation(summary = "店铺售后单分页（可按状态/类型筛选）")
    @GetMapping
    @PreAuthorize("hasAuthority('aftersale:shop:aftersale:query')")
    public Result<AftersalePageResp> shopOrders(@RequestParam(required = false) Integer status,
                                                @RequestParam(required = false) Integer type,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer size) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(aftersaleQueryAppService.shopOrders(shop.tenantId(), shop.shopId(),
                status, type, page, size));
    }

    @Operation(summary = "售后单详情（含退货包裹 / 验收记录 / 退款进度）")
    @GetMapping("/{aftersaleNo}")
    @PreAuthorize("hasAuthority('aftersale:shop:aftersale:query')")
    public Result<AftersaleDetailResp> detail(@PathVariable String aftersaleNo) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(aftersaleQueryAppService.detail(shop.tenantId(), aftersaleNo, null));
    }

    @Operation(summary = "售后进度日志（时间升序）")
    @GetMapping("/{aftersaleNo}/logs")
    @PreAuthorize("hasAuthority('aftersale:shop:aftersale:query')")
    public Result<List<AftersalePageResp.LogItem>> logs(@PathVariable String aftersaleNo) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(aftersaleQueryAppService.logs(shop.tenantId(), aftersaleNo, null));
    }
}
