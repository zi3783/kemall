package com.kemall.fulfill.fulfillment.controller;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import com.kemall.fulfill.fulfillment.application.service.FulfillmentQueryAppService;
import com.kemall.fulfill.fulfillment.application.service.ShipmentReceiveAppService;
import com.kemall.fulfill.fulfillment.controller.dto.FulfillmentDetailResp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消费者端确认收货接口。
 *
 * <p>一键签收该交易订单下所有在途包裹，签收后返回最新履约详情；校验订单归属
 * （tenant + userId），已完成订单重复确认收货幂等返回。</p>
 */
@Tag(name = "消费者履约")
@RestController
@RequestMapping("/v1/fulfill/orders")
@RequiredArgsConstructor
public class ConsumerReceiveController {

    private final ShipmentReceiveAppService shipmentReceiveAppService;

    private final FulfillmentQueryAppService fulfillmentQueryAppService;

    @Operation(summary = "确认收货（签收该订单全部在途包裹）")
    @PostMapping("/{orderNo}/receive")
    public Result<FulfillmentDetailResp> receive(@PathVariable String orderNo) {
        LoginUser user = UserContext.required();
        long tenantId = requireTenantId(user);
        shipmentReceiveAppService.receiveByConsumer(tenantId, user.getUserId(), orderNo);
        return Result.success(fulfillmentQueryAppService.consumerDetailByOrderNo(
                tenantId, user.getUserId(), orderNo));
    }

    private long requireTenantId(LoginUser user) {
        Long tenantId = user.getTenantId();
        if (tenantId == null || tenantId <= 0) {
            throw new BusinessException(ErrorCodes.TENANT_REQUIRED);
        }
        return tenantId;
    }
}
