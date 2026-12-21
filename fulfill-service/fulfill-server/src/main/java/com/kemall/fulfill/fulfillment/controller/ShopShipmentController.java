package com.kemall.fulfill.fulfillment.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import com.kemall.common.security.context.WorkspaceContexts;
import com.kemall.fulfill.fulfillment.application.service.ShipmentCreateAppService;
import com.kemall.fulfill.fulfillment.application.service.ShipmentDispatchAppService;
import com.kemall.fulfill.fulfillment.application.service.ShipmentReceiveAppService;
import com.kemall.fulfill.fulfillment.application.dto.ShipmentReceiveCommand;
import com.kemall.fulfill.fulfillment.controller.dto.LogisticsTrackCreateRequest;
import com.kemall.fulfill.fulfillment.controller.dto.LogisticsTrackResp;
import com.kemall.fulfill.fulfillment.controller.dto.ShipmentCreateRequest;
import com.kemall.fulfill.fulfillment.controller.dto.ShipmentCreateResp;
import com.kemall.fulfill.fulfillment.controller.dto.ShipmentDispatchRequest;
import com.kemall.fulfill.fulfillment.controller.dto.ShipmentResp;
import com.kemall.fulfill.logistics.application.service.LogisticsTrackAppService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 店铺端发货接口（创建发货单 / 拆包 / 确认发货 / 物流轨迹 / 确认签收）。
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

    private final ShipmentDispatchAppService shipmentDispatchAppService;

    private final ShipmentReceiveAppService shipmentReceiveAppService;

    private final LogisticsTrackAppService logisticsTrackAppService;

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

    @Operation(summary = "确认发货（20 待发货 → 30 已发货，计入已发数量）")
    @PostMapping("/{fulfillmentNo}/shipments/{shipmentNo}/dispatch")
    @PreAuthorize("hasAuthority('fulfill:shop:fulfillment:ship')")
    public Result<ShipmentResp> dispatchShipment(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                 @PathVariable String fulfillmentNo,
                                                 @PathVariable String shipmentNo,
                                                 @RequestBody ShipmentDispatchRequest request) {
        var shop = WorkspaceContexts.requireShop();
        var shipment = shipmentDispatchAppService.dispatch(request.toCommand(
                shop.tenantId(), shop.shopId(), fulfillmentNo, shipmentNo, idempotencyKey));
        return Result.success(ShipmentResp.from(shipment));
    }

    @Operation(summary = "店铺手工确认签收（包裹 30/40/50/70 可签收，幂等）")
    @PostMapping("/{fulfillmentNo}/shipments/{shipmentNo}/receive")
    @PreAuthorize("hasAuthority('fulfill:shop:fulfillment:ship')")
    public Result<ShipmentResp> receiveShipment(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                @PathVariable String fulfillmentNo,
                                                @PathVariable String shipmentNo) {
        var shop = WorkspaceContexts.requireShop();
        var shipment = shipmentReceiveAppService.receiveByShop(new ShipmentReceiveCommand(
                shop.tenantId(), shop.shopId(), fulfillmentNo, shipmentNo,
                UserContext.currentUserId(), idempotencyKey));
        return Result.success(ShipmentResp.from(shipment));
    }

    @Operation(summary = "手工录入物流轨迹（包裹 30/40/50/70 可录入，按事件幂等）")
    @PostMapping("/{fulfillmentNo}/shipments/{shipmentNo}/tracks")
    @PreAuthorize("hasAuthority('fulfill:shop:fulfillment:ship')")
    public Result<LogisticsTrackResp> recordTrack(@PathVariable String fulfillmentNo,
                                                  @PathVariable String shipmentNo,
                                                  @RequestBody LogisticsTrackCreateRequest request) {
        var shop = WorkspaceContexts.requireShop();
        var track = logisticsTrackAppService.recordManual(request.toCommand(
                shop.tenantId(), shop.shopId(), fulfillmentNo, shipmentNo));
        return Result.success(LogisticsTrackResp.from(track));
    }

    @Operation(summary = "主动同步物流轨迹（调用物流服务商，返回本轮新增轨迹）")
    @PostMapping("/{fulfillmentNo}/shipments/{shipmentNo}/tracks/sync")
    @PreAuthorize("hasAuthority('fulfill:shop:fulfillment:ship')")
    public Result<List<LogisticsTrackResp>> syncTracks(@PathVariable String fulfillmentNo,
                                                       @PathVariable String shipmentNo) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(logisticsTrackAppService.sync(shop.tenantId(), shop.shopId(),
                fulfillmentNo, shipmentNo).stream().map(LogisticsTrackResp::from).toList());
    }

    @Operation(summary = "查询物流轨迹（最新在前）")
    @GetMapping("/{fulfillmentNo}/shipments/{shipmentNo}/tracks")
    @PreAuthorize("hasAuthority('fulfill:shop:fulfillment:detail')")
    public Result<List<LogisticsTrackResp>> listTracks(@PathVariable String fulfillmentNo,
                                                       @PathVariable String shipmentNo) {
        var shop = WorkspaceContexts.requireShop();
        return Result.success(logisticsTrackAppService.list(shop.tenantId(), shop.shopId(),
                fulfillmentNo, shipmentNo).stream().map(LogisticsTrackResp::from).toList());
    }
}
