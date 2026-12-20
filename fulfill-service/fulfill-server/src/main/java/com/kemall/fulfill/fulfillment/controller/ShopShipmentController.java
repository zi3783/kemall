package com.kemall.fulfill.fulfillment.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.WorkspaceContexts;
import com.kemall.fulfill.fulfillment.application.service.ShipmentCreateAppService;
import com.kemall.fulfill.fulfillment.controller.dto.ShipmentCreateRequest;
import com.kemall.fulfill.fulfillment.controller.dto.ShipmentCreateResp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 店铺端发货接口（创建发货单 / 拆包）。
 *
 * <p>幂等：必须携带 {@code Idempotency-Key}；同 key 同参重放返回同一包裹，
 * 同 key 异参返回 47026。</p>
 */
@Tag(name = "店铺端发货")
@RestController
@RequestMapping("/v1/fulfill/shop/fulfillments")
@RequiredArgsConstructor
public class ShopShipmentController {

    private final ShipmentCreateAppService shipmentCreateAppService;

    @Operation(summary = "创建发货单（携带运单号=已发货，不携带=待发货；支持拆包）")
    @PostMapping("/{fulfillmentNo}/shipments")
    @PreAuthorize("hasAuthority('fulfill:shop:fulfillment:ship')")
    public Result<ShipmentCreateResp> createShipment(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                     @PathVariable String fulfillmentNo,
                                                     @RequestBody ShipmentCreateRequest request) {
        var shop = WorkspaceContexts.requireShop();
        var shipment = shipmentCreateAppService.create(request.toCommand(
                shop.tenantId(), shop.shopId(), fulfillmentNo, idempotencyKey));
        return Result.success(ShipmentCreateResp.from(shipment, fulfillmentNo));
    }
}
