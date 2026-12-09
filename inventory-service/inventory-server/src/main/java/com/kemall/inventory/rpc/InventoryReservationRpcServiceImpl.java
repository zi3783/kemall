package com.kemall.inventory.rpc;

import com.kemall.inventory.api.dto.reservation.ReserveOrderLine;
import com.kemall.inventory.api.dto.reservation.ReserveStockRequest;
import com.kemall.inventory.api.dto.reservation.ReservationInfo;
import com.kemall.inventory.api.dto.reservation.ReservationItemInfo;
import com.kemall.inventory.api.rpc.InventoryReservationRpcService;
import com.kemall.inventory.api.rpc.dto.ReservationItemRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveOrderLineRpc;
import com.kemall.inventory.api.rpc.dto.ReserveStockRpcRequest;
import com.kemall.inventory.reservation.application.service.ReservationCommandAppService;
import com.kemall.inventory.warehouse.application.support.AccessScope;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 库存预占 RPC Provider。
 *
 * <p>预占须店铺发起（shopId > 0），由 {@code ReservationCommandAppService} 内部校验。</p>
 */
@DubboService
@RequiredArgsConstructor
public class InventoryReservationRpcServiceImpl implements InventoryReservationRpcService {

    private final ReservationCommandAppService reservationCommandAppService;

    @Override
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:reserve','inventory:shop:reservation:reserve')")
    public ReservationRpcInfo reserve(String idempotencyKey, ReserveStockRpcRequest request) {
        AccessScope scope = AccessScope.current();
        ReserveStockRequest req = new ReserveStockRequest();
        req.setOrderNo(request.getOrderNo());
        req.setExpireAt(request.getExpireAt());
        req.setLines(request.getLines() == null ? null :
                request.getLines().stream().map(this::toOrderLine).toList());
        return toRpcInfo(reservationCommandAppService.reserve(
                scope.tenantId(), scope.shopId(), idempotencyKey, req));
    }

    @Override
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:deduct','inventory:shop:reservation:deduct')")
    public ReservationRpcInfo deduct(String idempotencyKey, String reservationNo) {
        AccessScope scope = AccessScope.current();
        return toRpcInfo(reservationCommandAppService.deduct(
                scope.tenantId(), scope.shopId(), idempotencyKey, reservationNo));
    }

    @Override
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:release','inventory:shop:reservation:release')")
    public ReservationRpcInfo release(String idempotencyKey, String reservationNo) {
        AccessScope scope = AccessScope.current();
        return toRpcInfo(reservationCommandAppService.release(
                scope.tenantId(), scope.shopId(), idempotencyKey, reservationNo));
    }

    private ReserveOrderLine toOrderLine(ReserveOrderLineRpc rpc) {
        ReserveOrderLine line = new ReserveOrderLine();
        line.setOrderLineNo(rpc.getOrderLineNo());
        line.setSkuId(rpc.getSkuId());
        line.setQuantity(rpc.getQuantity());
        return line;
    }

    private ReservationRpcInfo toRpcInfo(ReservationInfo info) {
        return ReservationRpcInfo.builder()
                .id(info.getId())
                .tenantId(info.getTenantId())
                .shopId(info.getShopId())
                .reservationNo(info.getReservationNo())
                .orderNo(info.getOrderNo())
                .status(info.getStatus())
                .expireAt(info.getExpireAt())
                .reservedAt(info.getReservedAt())
                .deductedAt(info.getDeductedAt())
                .releasedAt(info.getReleasedAt())
                .expiredAt(info.getExpiredAt())
                .createdAt(info.getCreatedAt())
                .items(info.getItems() == null ? null : info.getItems().stream().map(this::toRpcInfo).toList())
                .build();
    }

    private ReservationItemRpcInfo toRpcInfo(ReservationItemInfo item) {
        return ReservationItemRpcInfo.builder()
                .id(item.getId())
                .orderLineNo(item.getOrderLineNo())
                .stockId(item.getStockId())
                .skuId(item.getSkuId())
                .warehouseId(item.getWarehouseId())
                .shopId(item.getShopId())
                .quantity(item.getQuantity())
                .createdAt(item.getCreatedAt())
                .build();
    }
}
