package com.kemall.aftersale.aftersale.controller;

import com.kemall.aftersale.aftersale.application.dto.AftersaleApplyCommand;
import com.kemall.aftersale.aftersale.application.service.AftersaleApplyAppService;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleApplyReq;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleApplyResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 消费者售后申请接口。
 *
 * <p>消费者访问令牌不携带租户/店铺上下文：{@code tenantId} 由调用方（门店端 H5/小程序
 * 所在租户）以请求参数传入，服务端以 Trade 快照的 tenantId / shopId / userId 反向校验，
 * 不一致按越权拒绝。身份（userId）仍取自访问令牌。</p>
 *
 * <p>幂等：必须携带 {@code Idempotency-Key}；同键同参重放返回首次申请结果，
 * 同键异参拒绝（52021），处理中可接管重试。</p>
 */
@Tag(name = "消费者售后")
@RestController
@RequestMapping("/v1/aftersale/orders")
@RequiredArgsConstructor
public class AftersaleApplyController {

    private final AftersaleApplyAppService aftersaleApplyAppService;

    @Operation(summary = "申请售后（对指定订单创建售后单）")
    @PostMapping("/{orderNo}/apply")
    public Result<AftersaleApplyResp> apply(
            @PathVariable String orderNo,
            @Parameter(description = "租户 ID（订单所属租户，由调用方传入）")
            @RequestParam long tenantId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody AftersaleApplyReq req) {
        long userId = UserContext.required().getUserId();
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "Idempotency-Key required"));
        }
        AftersaleApplyCommand command = req.toCommand(tenantId, userId, orderNo, idempotencyKey);
        return Result.success(aftersaleApplyAppService.apply(command));
    }
}
