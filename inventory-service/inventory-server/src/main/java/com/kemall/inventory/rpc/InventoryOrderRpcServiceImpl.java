package com.kemall.inventory.rpc;

import com.kemall.inventory.api.dto.reservation.ReservationInfo;
import com.kemall.inventory.api.dto.reservation.ReservationItemInfo;
import com.kemall.inventory.api.dto.reservation.ReserveOrderLine;
import com.kemall.inventory.api.dto.reservation.ReserveStockRequest;
import com.kemall.inventory.api.dto.stock.StockDetailInfo;
import com.kemall.inventory.api.dto.stock.StockSummaryInfo;
import com.kemall.inventory.api.rpc.InventoryOrderRpcService;
import com.kemall.inventory.api.rpc.dto.ReservationItemRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveOrderLineRpc;
import com.kemall.inventory.api.rpc.dto.ReserveStockRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockAftersaleInboundLineRpc;
import com.kemall.inventory.api.rpc.dto.StockAftersaleInboundRpcResult;
import com.kemall.inventory.api.rpc.dto.StockCompensateLineRpc;
import com.kemall.inventory.api.rpc.dto.StockDetailRpcInfo;
import com.kemall.inventory.api.rpc.dto.StockSummaryRpcInfo;
import com.kemall.inventory.reservation.application.service.ReservationCommandAppService;
import com.kemall.inventory.stock.application.service.StockQueryAppService;
import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;
import com.kemall.inventory.stock.domain.gateway.ShopTenancyGateway;
import com.kemall.inventory.stock.operation.application.service.StockOperationAppService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 订单链路库存 RPC Provider（C 端）。
 *
 * <p>消费者 token 无 tenantId/shopId，租户上下文由调用方（订单服务）显式传入。
 * 本入口<b>不加 @PreAuthorize</b>（消费者无库存权限码），统一先经
 * {@link ShopTenancyGateway} 做 shop↔tenant 归属与状态校验（fail-close），
 * 再调用既有 AppService。B/C 端共用同一套应用服务与领域逻辑。</p>
 */
@DubboService
@RequiredArgsConstructor
public class InventoryOrderRpcServiceImpl implements InventoryOrderRpcService {

    private final ShopTenancyGateway shopTenancyGateway;

    private final StockQueryAppService stockQueryAppService;

    private final ReservationCommandAppService reservationCommandAppService;

    private final StockOperationAppService stockOperationAppService;

    @Override
    public List<StockDetailRpcInfo> queryAvailable(long tenantId, long shopId, long skuId) {
        shopTenancyGateway.assertShopOperable(tenantId, shopId);
        return stockQueryAppService.visibleBySku(tenantId, shopId, skuId)
                .stream().map(this::toRpcInfo).toList();
    }

    @Override
    public Map<Long, StockSummaryRpcInfo> batchQueryAvailable(long tenantId, long shopId, List<Long> skuIds) {
        shopTenancyGateway.assertShopOperable(tenantId, shopId);
        return stockQueryAppService.visibleBatchQuery(tenantId, shopId, skuIds)
                .entrySet().stream().collect(Collectors.toMap(
                        Map.Entry::getKey, e -> toRpcInfo(e.getValue())));
    }

    @Override
    public ReservationRpcInfo reserve(String idempotencyKey, ReserveStockRpcRequest request) {
        if (request == null || request.getTenantId() == null || request.getShopId() == null) {
            throw new StockBusinessException(StockErrorCode.STOCK_SHOP_UNAVAILABLE);
        }
        long tenantId = request.getTenantId();
        long shopId = request.getShopId();
        shopTenancyGateway.assertShopOperable(tenantId, shopId);

        ReserveStockRequest req = new ReserveStockRequest();
        req.setOrderNo(request.getOrderNo());
        req.setExpireAt(request.getExpireAt());
        req.setLines(request.getLines() == null ? null :
                request.getLines().stream().map(this::toOrderLine).toList());
        return toRpcInfo(reservationCommandAppService.reserve(tenantId, shopId, idempotencyKey, req));
    }

    @Override
    public ReservationRpcInfo deduct(String idempotencyKey, long tenantId, long shopId, String reservationNo) {
        shopTenancyGateway.assertShopOperable(tenantId, shopId);
        return toRpcInfo(reservationCommandAppService.deduct(tenantId, shopId, idempotencyKey, reservationNo));
    }

    @Override
    public ReservationRpcInfo release(String idempotencyKey, long tenantId, long shopId, String reservationNo) {
        shopTenancyGateway.assertShopOperable(tenantId, shopId);
        return toRpcInfo(reservationCommandAppService.release(tenantId, shopId, idempotencyKey, reservationNo));
    }

    @Override
    public ReservationRpcInfo releaseByOrder(String idempotencyKey, long tenantId, long shopId, String orderNo) {
        shopTenancyGateway.assertShopOperable(tenantId, shopId);
        return toRpcInfo(reservationCommandAppService.releaseByOrder(tenantId, shopId, idempotencyKey, orderNo));
    }

    @Override
    public void compensate(String idempotencyKey, long tenantId, long shopId, String orderNo,
                           List<StockCompensateLineRpc> lines) {
        shopTenancyGateway.assertShopOperable(tenantId, shopId);
        List<ReservationCommandAppService.CompensateLine> domainLines = lines == null ? List.of()
                : lines.stream()
                .map(l -> new ReservationCommandAppService.CompensateLine(
                        l.getSkuId() == null ? 0L : l.getSkuId(),
                        l.getQuantity() == null ? 0L : l.getQuantity()))
                .toList();
        reservationCommandAppService.compensateInbound(tenantId, shopId, idempotencyKey, orderNo, domainLines);
    }

    @Override
    public StockAftersaleInboundRpcResult aftersaleInbound(String idempotencyKey, long tenantId, long shopId,
                                                           String aftersaleNo, StockAftersaleInboundLineRpc line) {
        shopTenancyGateway.assertShopOperable(tenantId, shopId);
        if (idempotencyKey == null || idempotencyKey.isBlank() || aftersaleNo == null || aftersaleNo.isBlank()
                || line == null || line.getSkuId() == null || line.getQuantity() == null) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        StockOperationAppService.AftersaleInboundSnapshot snapshot = stockOperationAppService.aftersaleInbound(
                tenantId, shopId, idempotencyKey, aftersaleNo, line.getSkuId(), line.getQuantity());
        return StockAftersaleInboundRpcResult.builder()
                .operationNo(snapshot.operationNo())
                .warehouseId(snapshot.warehouseId())
                .stockOwnerShopId(snapshot.stockOwnerShopId())
                .skuId(snapshot.skuId())
                .quantity(snapshot.quantity())
                .onHandQtyAfter(snapshot.onHandQtyAfter())
                .build();
    }

    private ReserveOrderLine toOrderLine(ReserveOrderLineRpc rpc) {
        ReserveOrderLine line = new ReserveOrderLine();
        line.setOrderLineNo(rpc.getOrderLineNo());
        line.setSkuId(rpc.getSkuId());
        line.setQuantity(rpc.getQuantity());
        return line;
    }

    private StockDetailRpcInfo toRpcInfo(StockDetailInfo info) {
        return StockDetailRpcInfo.builder()
                .stockId(info.getStockId())
                .tenantId(info.getTenantId())
                .shopId(info.getShopId())
                .skuId(info.getSkuId())
                .warehouseId(info.getWarehouseId())
                .onHandQty(info.getOnHandQty())
                .reservedQty(info.getReservedQty())
                .safetyQty(info.getSafetyQty())
                .availableQty(info.getAvailableQty())
                .version(info.getVersion())
                .createdAt(info.getCreatedAt())
                .updatedAt(info.getUpdatedAt())
                .build();
    }

    private StockSummaryRpcInfo toRpcInfo(StockSummaryInfo info) {
        return StockSummaryRpcInfo.builder()
                .skuId(info.getSkuId())
                .onHandQty(info.getOnHandQty())
                .reservedQty(info.getReservedQty())
                .safetyQty(info.getSafetyQty())
                .availableQty(info.getAvailableQty())
                .warehouseCount(info.getWarehouseCount())
                .build();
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
