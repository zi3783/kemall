package com.kemall.aftersale.aftersale.controller;

import com.kemall.aftersale.aftersale.application.dto.AftersaleDispatchCommand;
import com.kemall.aftersale.aftersale.application.dto.AftersaleReturnCommand;
import com.kemall.aftersale.aftersale.application.service.AftersaleReturnAppService;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleDispatchReq;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleReturnReq;
import com.kemall.aftersale.aftersale.controller.dto.ReturnShipmentResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 消费者退货接口（创建退货包裹 / 填写退货物流）。
 *
 * <p>消费者访问令牌不携带租户/店铺上下文：{@code tenantId} 由调用方传入；
 * 店铺按售后单定位回填，消费者身份（userId）取自访问令牌并校验归属。</p>
 *
 * <p>两个操作均需 {@code Idempotency-Key}：同键同参重放返回首执结果。
 * 跨包裹累计寄回数量不超过审核通过数量（售后明细行锁下校验）。</p>
 */
@Tag(name = "消费者售后")
@RestController
@RequestMapping("/v1/aftersale/orders")
@RequiredArgsConstructor
public class ConsumerReturnController {

    private final AftersaleReturnAppService aftersaleReturnAppService;

    @Operation(summary = "创建退货包裹（可同时填物流即寄出）")
    @PostMapping("/{aftersaleNo}/returns")
    public Result<ReturnShipmentResp> createReturn(
            @PathVariable String aftersaleNo,
            @Parameter(description = "租户 ID（售后单所属租户，由调用方传入）")
            @RequestParam long tenantId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody AftersaleReturnReq req) {
        long userId = UserContext.required().getUserId();
        AftersaleReturnCommand command = req.toCommand(tenantId, userId,
                aftersaleNo, requireKey(idempotencyKey));
        return Result.success(aftersaleReturnAppService.createReturn(command));
    }

    @Operation(summary = "填写退货物流（待寄出包裹 → 运输中）")
    @PostMapping("/{aftersaleNo}/returns/{returnNo}/dispatch")
    public Result<ReturnShipmentResp> dispatch(
            @PathVariable String aftersaleNo,
            @PathVariable String returnNo,
            @Parameter(description = "租户 ID（售后单所属租户，由调用方传入）")
            @RequestParam long tenantId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody AftersaleDispatchReq req) {
        long userId = UserContext.required().getUserId();
        AftersaleDispatchCommand command = req.toCommand(tenantId, userId,
                aftersaleNo, returnNo, requireKey(idempotencyKey));
        return Result.success(aftersaleReturnAppService.dispatch(command));
    }

    private String requireKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "Idempotency-Key required"));
        }
        return idempotencyKey;
    }
}
