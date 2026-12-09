package com.kemall.inventory.rpc;

import com.kemall.inventory.api.dto.stock.AdjustStockRequest;
import com.kemall.inventory.api.dto.stock.BatchStockQueryRequest;
import com.kemall.inventory.api.dto.stock.InitializeStockRequest;
import com.kemall.inventory.api.dto.stock.InboundStockRequest;
import com.kemall.inventory.api.dto.stock.StockDetailInfo;
import com.kemall.inventory.api.dto.stock.StockSummaryInfo;
import com.kemall.inventory.api.rpc.InventoryStockRpcService;
import com.kemall.inventory.api.rpc.dto.StockAdjustRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockBatchQueryRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockDetailRpcInfo;
import com.kemall.inventory.api.rpc.dto.StockInboundRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockInitializeRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockSummaryRpcInfo;
import com.kemall.inventory.stock.application.service.StockQueryAppService;
import com.kemall.inventory.stock.operation.application.service.StockOperationAppService;
import com.kemall.inventory.warehouse.application.support.AccessScope;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.Map;

/**
 * 库存 RPC Provider。
 *
 * <p>仅做：取 AccessScope → 转换请求 DTO → 调 AppService → 转换响应 DTO。
 * 权限由 {@code @PreAuthorize} 校验，租户 / 店铺上下文由 Dubbo attachment 的 JWT
 * 经 {@code TokenAuthenticationFilter} 重建。</p>
 */
@DubboService
@RequiredArgsConstructor
public class InventoryStockRpcServiceImpl implements InventoryStockRpcService {

    private final StockOperationAppService stockOperationAppService;

    private final StockQueryAppService stockQueryAppService;

    @Override
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    public List<StockDetailRpcInfo> queryBySku(long skuId) {
        AccessScope scope = AccessScope.current();
        return stockQueryAppService.bySku(scope.tenantId(), scope.shopId(), skuId)
                .stream().map(this::toRpcInfo).toList();
    }

    @Override
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    public Map<Long, StockSummaryRpcInfo> batchQuery(StockBatchQueryRpcRequest request) {
        AccessScope scope = AccessScope.current();
        BatchStockQueryRequest req = new BatchStockQueryRequest();
        req.setSkuIds(request.getSkuIds());
        return stockQueryAppService.batchQuery(scope.tenantId(), scope.shopId(), req)
                .entrySet().stream().collect(java.util.stream.Collectors.toMap(
                        Map.Entry::getKey, e -> toRpcInfo(e.getValue())));
    }

    @Override
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:initialize','inventory:shop:stock:initialize')")
    public StockDetailRpcInfo initialize(String idempotencyKey, StockInitializeRpcRequest request) {
        AccessScope scope = AccessScope.current();
        InitializeStockRequest req = new InitializeStockRequest();
        req.setSkuId(request.getSkuId());
        req.setWarehouseId(request.getWarehouseId());
        req.setOnHandQty(request.getOnHandQty());
        req.setSafetyQty(request.getSafetyQty());
        return toRpcInfo(stockOperationAppService.initialize(scope.tenantId(), scope.shopId(), idempotencyKey, req));
    }

    @Override
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:inbound','inventory:shop:stock:inbound')")
    public StockDetailRpcInfo inbound(String idempotencyKey, StockInboundRpcRequest request) {
        AccessScope scope = AccessScope.current();
        InboundStockRequest req = new InboundStockRequest();
        req.setSkuId(request.getSkuId());
        req.setWarehouseId(request.getWarehouseId());
        req.setQuantity(request.getQuantity());
        return toRpcInfo(stockOperationAppService.inbound(scope.tenantId(), scope.shopId(), idempotencyKey, req));
    }

    @Override
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:adjust','inventory:shop:stock:adjust')")
    public StockDetailRpcInfo adjust(String idempotencyKey, StockAdjustRpcRequest request) {
        AccessScope scope = AccessScope.current();
        AdjustStockRequest req = new AdjustStockRequest();
        req.setSkuId(request.getSkuId());
        req.setWarehouseId(request.getWarehouseId());
        req.setDelta(request.getDelta());
        return toRpcInfo(stockOperationAppService.adjust(scope.tenantId(), scope.shopId(), idempotencyKey, req));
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
}
