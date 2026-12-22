package com.kemall.aftersale.aftersale.controller;

import com.kemall.aftersale.aftersale.application.dto.AftersaleStartRefundCommand;
import com.kemall.aftersale.aftersale.application.service.AftersaleRefundOrchestrationAppService;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleApplyResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import com.kemall.common.security.context.WorkspaceContexts;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 店铺端退款编排接口（强制店铺工作空间 + 店铺级权限码）。
 *
 * <p>仅退款（type=1）整单审核通过后由审核服务自动发起（固定幂等键，失败可在此
 * 手动重试）；退货退款（type=2）验收完成后由此接口发起。V1 全额口径：按审核
 * 通过数量与金额一次发起。同键同参重放返回最新订单视图。</p>
 */
@Tag(name = "店铺端售后退款")
@RestController
@RequestMapping("/v1/aftersale/shop/orders")
@RequiredArgsConstructor
public class ShopAftersaleRefundController {

    private final AftersaleRefundOrchestrationAppService refundOrchestrationAppService;

    @Operation(summary = "发起退款编排（Trade 创建退款单，全额口径）")
    @PostMapping("/{aftersaleNo}/start-refund")
    @PreAuthorize("hasAuthority('aftersale:shop:aftersale:refund')")
    public Result<AftersaleApplyResp> startRefund(@PathVariable String aftersaleNo,
                                                  @RequestHeader("Idempotency-Key") String idempotencyKey) {
        var shop = WorkspaceContexts.requireShop();
        Long operatorId = UserContext.current().map(user -> user.getUserId()).orElse(null);
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "Idempotency-Key required"));
        }
        AftersaleStartRefundCommand command = new AftersaleStartRefundCommand(shop.tenantId(),
                shop.shopId(), operatorId, aftersaleNo, idempotencyKey);
        return Result.success(refundOrchestrationAppService.startRefund(command));
    }
}
