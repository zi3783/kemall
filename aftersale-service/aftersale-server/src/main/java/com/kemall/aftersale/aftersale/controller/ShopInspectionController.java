package com.kemall.aftersale.aftersale.controller;

import com.kemall.aftersale.aftersale.application.dto.AftersaleInspectCommand;
import com.kemall.aftersale.aftersale.application.service.AftersaleInspectAppService;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleInspectReq;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleInspectionResp;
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
 * 店铺端退货验收接口（强制店铺工作空间 + 店铺级权限码）。
 *
 * <p>按包裹登记验收：received = accepted + rejected；通过数量触发 Inventory
 * 退货入库；全部包裹验收完成后售后单迁移处理中 / 验收不通过。</p>
 */
@Tag(name = "店铺端售后验收")
@RestController
@RequestMapping("/v1/aftersale/shop/returns")
@RequiredArgsConstructor
public class ShopInspectionController {

    private final AftersaleInspectAppService aftersaleInspectAppService;

    @Operation(summary = "验收登记（按包裹，通过数量触发入库）")
    @PostMapping("/{returnNo}/inspect")
    @PreAuthorize("hasAuthority('aftersale:shop:returns:inspect')")
    public Result<AftersaleInspectionResp> inspect(@PathVariable String returnNo,
                                                   @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                   @RequestBody AftersaleInspectReq req) {
        var shop = WorkspaceContexts.requireShop();
        Long operatorId = UserContext.current().map(user -> user.getUserId()).orElse(null);
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "Idempotency-Key required"));
        }
        AftersaleInspectCommand command = req.toCommand(shop.tenantId(), shop.shopId(), operatorId,
                returnNo, idempotencyKey);
        return Result.success(aftersaleInspectAppService.inspect(command));
    }
}
