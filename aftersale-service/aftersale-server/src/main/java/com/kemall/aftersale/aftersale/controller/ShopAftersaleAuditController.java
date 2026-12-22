package com.kemall.aftersale.aftersale.controller;

import com.kemall.aftersale.aftersale.application.dto.AftersaleAuditCommand;
import com.kemall.aftersale.aftersale.application.service.AftersaleAuditAppService;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleApplyResp;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleAuditReq;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 店铺端售后审核接口（强制店铺工作空间 + 店铺级权限码）。
 *
 * <p>多轮审核：每轮可部分通过或整体拒绝；拒绝即终态并释放 Trade 售后占用；
 * 仅退款整单通过后自动进入退款编排（由退款编排服务发起）。</p>
 */
@Tag(name = "店铺端售后")
@RestController
@RequestMapping("/v1/aftersale/shop/orders")
@RequiredArgsConstructor
public class ShopAftersaleAuditController {

    private final AftersaleAuditAppService aftersaleAuditAppService;

    @Operation(summary = "审核售后单（部分通过 / 整体拒绝）")
    @PostMapping("/{aftersaleNo}/audit")
    @PreAuthorize("hasAuthority('aftersale:shop:aftersale:audit')")
    public Result<AftersaleApplyResp> audit(@PathVariable String aftersaleNo,
                                            @RequestHeader("Idempotency-Key") String idempotencyKey,
                                            @RequestBody AftersaleAuditReq req) {
        var shop = WorkspaceContexts.requireShop();
        Long operatorId = UserContext.current().map(user -> user.getUserId()).orElse(null);
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "Idempotency-Key required"));
        }
        AftersaleAuditCommand command = req.toCommand(shop.tenantId(), shop.shopId(), operatorId,
                aftersaleNo, idempotencyKey);
        return Result.success(aftersaleAuditAppService.audit(command));
    }
}
