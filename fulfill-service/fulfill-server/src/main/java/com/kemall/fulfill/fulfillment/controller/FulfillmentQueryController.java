package com.kemall.fulfill.fulfillment.controller;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import com.kemall.fulfill.fulfillment.application.service.FulfillmentQueryAppService;
import com.kemall.fulfill.fulfillment.controller.dto.FulfillmentDetailResp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消费者端履约查询接口（按交易订单号 / 履约单号，校验订单归属）。
 */
@Tag(name = "消费者履约查询")
@RestController
@RequestMapping("/v1/fulfill")
@RequiredArgsConstructor
public class FulfillmentQueryController {

    private final FulfillmentQueryAppService fulfillmentQueryAppService;

    @Operation(summary = "按交易订单号查询履约单（含明细与收货地址快照）")
    @GetMapping("/orders/{orderNo}")
    public Result<FulfillmentDetailResp> detailByOrderNo(@PathVariable String orderNo) {
        LoginUser user = UserContext.required();
        return Result.success(fulfillmentQueryAppService.consumerDetailByOrderNo(
                requireTenantId(user), user.getUserId(), orderNo));
    }

    @Operation(summary = "按履约单号查询履约单明细")
    @GetMapping("/fulfillments/{fulfillmentNo}")
    public Result<FulfillmentDetailResp> detailByFulfillmentNo(@PathVariable String fulfillmentNo) {
        LoginUser user = UserContext.required();
        return Result.success(fulfillmentQueryAppService.consumerDetail(
                requireTenantId(user), user.getUserId(), fulfillmentNo));
    }

    private long requireTenantId(LoginUser user) {
        Long tenantId = user.getTenantId();
        if (tenantId == null || tenantId <= 0) {
            throw new BusinessException(ErrorCodes.TENANT_REQUIRED);
        }
        return tenantId;
    }
}
