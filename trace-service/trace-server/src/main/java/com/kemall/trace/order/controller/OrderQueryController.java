package com.kemall.trace.order.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import com.kemall.trace.order.application.service.OrderQueryAppService;
import com.kemall.trace.order.controller.dto.OrderDetailResp;
import com.kemall.trace.order.controller.dto.OrderGroupDetailResp;
import com.kemall.trace.order.controller.dto.OrderGroupResp;
import com.kemall.trace.order.controller.dto.OrderSummaryResp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "消费者订单查询")
@RestController
@RequestMapping("/v1/trace")
@RequiredArgsConstructor
public class OrderQueryController {

    private final OrderQueryAppService orderQueryAppService;

    @Operation(summary = "消费者子订单列表")
    @GetMapping("/orders")
    public Result<PageResult<OrderSummaryResp>> pageOrders(@RequestParam(required = false) Integer status,
                                                           @RequestParam(required = false) Integer page,
                                                           @RequestParam(required = false) Integer size) {
        var user = UserContext.required();
        return Result.success(orderQueryAppService.pageConsumerOrders(
                user.getTenantId(), user.getUserId(), status, page, size, null, null));
    }

    @Operation(summary = "消费者子订单详情（含明细/支付/退款状态）")
    @GetMapping("/orders/{orderNo}")
    public Result<OrderDetailResp> orderDetail(@PathVariable String orderNo) {
        var user = UserContext.required();
        return Result.success(orderQueryAppService.consumerOrderDetail(
                user.getTenantId(), user.getUserId(), orderNo));
    }

    @Operation(summary = "消费者订单组列表")
    @GetMapping("/order-groups")
    public Result<PageResult<OrderGroupResp>> pageGroups(@RequestParam(required = false) Integer page,
                                                         @RequestParam(required = false) Integer size) {
        var user = UserContext.required();
        return Result.success(orderQueryAppService.pageConsumerGroups(
                user.getTenantId(), user.getUserId(), page, size));
    }

    @Operation(summary = "消费者订单组详情")
    @GetMapping("/order-groups/{groupNo}")
    public Result<OrderGroupDetailResp> groupDetail(@PathVariable String groupNo) {
        var user = UserContext.required();
        return Result.success(orderQueryAppService.consumerGroupDetail(
                user.getTenantId(), user.getUserId(), groupNo));
    }
}
