package com.kemall.trade.order.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import com.kemall.trade.order.application.dto.CreateOrderCommand;
import com.kemall.trade.order.application.dto.CreateOrderResult;
import com.kemall.trade.order.application.dto.SettlementCommand;
import com.kemall.trade.order.application.dto.SettlementResult;
import com.kemall.trade.order.application.service.OrderCreateAppService;
import com.kemall.trade.order.application.service.OrderSettlementAppService;
import com.kemall.trade.order.controller.dto.CreateOrderRequest;
import com.kemall.trade.order.controller.dto.SettlementRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 订单创建接口（C 端，仅要求登录态，不校验工作空间权限）。
 *
 * <p>幂等：Idempotency-Key 请求头必填；同键同参重放返回首次创建结果，
 * 同键异参拒绝（45042）。下单在 Seata TCC 全局事务内完成库存预占与订单落库。</p>
 */
@Tag(name = "订单创建")
@RestController
@RequestMapping("/v1/trace")
@RequiredArgsConstructor
public class OrderCreateController {

    private final OrderCreateAppService orderCreateAppService;

    private final OrderSettlementAppService orderSettlementAppService;

    /**
     * 结算试算：返回营销试算批次号与逐店铺优惠/应付，下单只凭该批次号查询，不再试算。
     */
    @Operation(summary = "结算试算（优惠试算，产出 calculationNo）")
    @PostMapping("/orders/settlement")
    public Result<SettlementResult> settle(@RequestBody(required = false) SettlementRequest request) {
        SettlementRequest req = request == null ? new SettlementRequest() : request;
        return Result.success(orderSettlementAppService.settle(SettlementCommand.builder()
                .userId(UserContext.required().getUserId())
                .shopId(req.getShopId())
                .currency(req.getCurrency())
                .couponCode(req.getCouponCode())
                .forceGroup(false)
                .build()));
    }

    /**
     * 创建订单：指定店铺为独立订单；不指定则按购物车全量分组（多店铺自动建组）。
     */
    @Operation(summary = "创建订单（独立订单/自动判定）")
    @PostMapping("/orders")
    public Result<CreateOrderResult> createOrder(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                 @RequestBody CreateOrderRequest request) {
        return Result.success(orderCreateAppService.createOrder(CreateOrderCommand.builder()
                .userId(UserContext.required().getUserId())
                .shopId(request.getShopId())
                .currency(request.getCurrency())
                .idempotencyKey(idempotencyKey)
                .calculationNo(request.getCalculationNo())
                .forceGroup(false)
                .receiver(request.getReceiver())
                .build()));
    }

    /**
     * 创建订单组：强制以订单组形式下单（即使单店铺）。
     */
    @Operation(summary = "创建订单组（跨店铺聚合）")
    @PostMapping("/order-groups")
    public Result<CreateOrderResult> createOrderGroup(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                      @RequestBody CreateOrderRequest request) {
        return Result.success(orderCreateAppService.createOrder(CreateOrderCommand.builder()
                .userId(UserContext.required().getUserId())
                .shopId(request.getShopId())
                .currency(request.getCurrency())
                .idempotencyKey(idempotencyKey)
                .calculationNo(request.getCalculationNo())
                .forceGroup(true)
                .receiver(request.getReceiver())
                .build()));
    }
}
