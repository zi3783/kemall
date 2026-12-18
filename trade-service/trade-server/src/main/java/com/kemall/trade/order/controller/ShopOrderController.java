package com.kemall.trade.order.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import com.kemall.common.security.context.WorkspaceContexts;
import com.kemall.trade.order.application.dto.CancelCommand;
import com.kemall.trade.order.application.dto.CancelResult;
import com.kemall.trade.order.application.dto.CancelScope;
import com.kemall.trade.order.application.service.CancellationApplicationService;
import com.kemall.trade.order.application.service.OrderQueryAppService;
import com.kemall.trade.order.controller.dto.CancelRequest;
import com.kemall.trade.order.controller.dto.OrderDetailResp;
import com.kemall.trade.order.controller.dto.OrderSummaryResp;
import com.kemall.trade.order.domain.model.CancelTriggerSource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 店铺端订单接口（强制店铺工作空间 + 店铺级权限码）。
 */
@Tag(name = "店铺端订单")
@RestController
@RequestMapping("/v1/trace/shop")
@RequiredArgsConstructor
public class ShopOrderController {

    private final OrderQueryAppService orderQueryAppService;

    private final CancellationApplicationService cancellationApplicationService;

    @Operation(summary = "店铺订单列表（待发货/已发货/已完成/取消中）")
    @GetMapping("/orders")
    @PreAuthorize("hasAuthority('trace:shop:order:list')")
    public Result<PageResult<OrderSummaryResp>> pageOrders(@RequestParam(required = false) String filter,
                                                           @RequestParam(required = false) Integer page,
                                                           @RequestParam(required = false) Integer size) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(orderQueryAppService.pageShopOrders(
                shop.tenantId(), shop.shopId(), filter, page, size));
    }

    @Operation(summary = "店铺订单详情")
    @GetMapping("/orders/{orderNo}")
    @PreAuthorize("hasAuthority('trace:shop:order:detail')")
    public Result<OrderDetailResp> orderDetail(@PathVariable String orderNo) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(orderQueryAppService.shopOrderDetail(
                shop.tenantId(), shop.shopId(), orderNo));
    }

    @Operation(summary = "店铺取消订单（未支付关闭 / 已支付退款）")
    @PostMapping("/orders/{orderNo}/cancel")
    @PreAuthorize("hasAuthority('trace:shop:order:cancel')")
    public Result<CancelResult> cancelOrder(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                            @PathVariable String orderNo,
                                            @RequestBody(required = false) CancelRequest request) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(cancellationApplicationService.cancel(CancelCommand.builder()
                .scope(CancelScope.ORDER)
                .tenantId(shop.tenantId())
                .targetNo(orderNo)
                .source(CancelTriggerSource.SHOP_MEMBER)
                .shopId(shop.shopId())
                .operatorId(UserContext.required().getUserId())
                .reasonType(request == null ? 3 : request.getReasonType())
                .reason(request == null ? null : request.getReason())
                .idempotencyKey(idempotencyKey)
                .build()));
    }
}
