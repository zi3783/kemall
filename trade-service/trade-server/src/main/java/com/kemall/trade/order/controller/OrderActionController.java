package com.kemall.trace.order.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import com.kemall.pay.api.rpc.dto.PaymentAttemptRpcInfo;
import com.kemall.trace.order.application.dto.CancelCommand;
import com.kemall.trace.order.application.dto.CancelResult;
import com.kemall.trace.order.application.dto.CancelScope;
import com.kemall.trace.order.application.dto.RefundCommand;
import com.kemall.trace.order.application.dto.RefundLine;
import com.kemall.trace.order.application.dto.RefundResult;
import com.kemall.trace.order.application.service.CancellationApplicationService;
import com.kemall.trace.order.application.service.FulfillmentAppService;
import com.kemall.trace.order.application.service.PayInitiateAppService;
import com.kemall.trace.order.application.service.RefundAppService;
import com.kemall.trace.order.controller.dto.CancelRequest;
import com.kemall.trace.order.controller.dto.PayRequest;
import com.kemall.trace.order.controller.dto.RefundRequest;
import com.kemall.trace.order.domain.model.CancelTriggerSource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "消费者订单操作")
@RestController
@RequestMapping("/v1/trace")
@RequiredArgsConstructor
public class OrderActionController {

    private final CancellationApplicationService cancellationApplicationService;

    private final RefundAppService refundAppService;

    private final FulfillmentAppService fulfillmentAppService;

    private final PayInitiateAppService payInitiateAppService;

    @Operation(summary = "发起支付（C 端点击立即支付）")
    @PostMapping("/orders/{orderNo}/pay")
    public Result<PaymentAttemptRpcInfo> pay(@PathVariable String orderNo,
                                             @RequestBody(required = false) PayRequest request) {
        var user = UserContext.required();
        return Result.success(payInitiateAppService.initiate(user.getTenantId(), user.getUserId(),
                orderNo, request == null ? null : request.getPaymentMethod()));
    }

    @Operation(summary = "取消子订单（未支付关闭 / 已支付退款）")
    @PostMapping("/orders/{orderNo}/cancel")
    public Result<CancelResult> cancelOrder(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                            @PathVariable String orderNo,
                                            @RequestBody(required = false) CancelRequest request) {
        var user = UserContext.required();
        return Result.success(cancellationApplicationService.cancel(CancelCommand.builder()
                .scope(CancelScope.ORDER)
                .tenantId(user.getTenantId())
                .targetNo(orderNo)
                .source(CancelTriggerSource.CONSUMER)
                .operatorId(user.getUserId())
                .reasonType(request == null ? 2 : request.getReasonType())
                .reason(request == null ? null : request.getReason())
                .idempotencyKey(idempotencyKey)
                .build()));
    }

    @Operation(summary = "取消订单组（all-or-nothing 预检）")
    @PostMapping("/order-groups/{groupNo}/cancel")
    public Result<CancelResult> cancelGroup(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                            @PathVariable String groupNo,
                                            @RequestBody(required = false) CancelRequest request) {
        var user = UserContext.required();
        return Result.success(cancellationApplicationService.cancel(CancelCommand.builder()
                .scope(CancelScope.GROUP)
                .tenantId(user.getTenantId())
                .targetNo(groupNo)
                .source(CancelTriggerSource.CONSUMER)
                .operatorId(user.getUserId())
                .reasonType(request == null ? 2 : request.getReasonType())
                .reason(request == null ? null : request.getReason())
                .idempotencyKey(idempotencyKey)
                .build()));
    }

    @Operation(summary = "SKU 维度退款（退满自动取消订单）")
    @PostMapping("/orders/{orderNo}/refund")
    public Result<RefundResult> refund(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                       @PathVariable String orderNo,
                                       @RequestBody RefundRequest request) {
        var user = UserContext.required();
        List<RefundLine> lines = request.getLines() == null ? List.of()
                : request.getLines().stream().map(source -> {
                    RefundLine line = new RefundLine();
                    line.setSkuId(source.getSkuId());
                    line.setQuantity(source.getQuantity());
                    return line;
                }).toList();
        return Result.success(refundAppService.refund(RefundCommand.builder()
                .tenantId(user.getTenantId())
                .orderNo(orderNo)
                .lines(lines)
                .reason(request.getReason())
                .operatorId(user.getUserId())
                .source(CancelTriggerSource.CONSUMER)
                .idempotencyKey(idempotencyKey)
                .build()));
    }

    @Operation(summary = "确认收货")
    @PostMapping("/orders/{orderNo}/receipt")
    public Result<Void> confirmReceipt(@PathVariable String orderNo) {
        var user = UserContext.required();
        fulfillmentAppService.confirmReceiptByConsumer(user.getTenantId(), user.getUserId(), orderNo);
        return Result.success();
    }
}
