package com.kemall.inventory.stock.application.service;

import com.kemall.inventory.api.dto.stock.AdjustStockRequest;
import com.kemall.inventory.api.dto.stock.InitializeStockRequest;
import com.kemall.inventory.api.dto.stock.InboundStockRequest;
import com.kemall.inventory.api.dto.stock.StockDetailInfo;
import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;
import com.kemall.inventory.stock.domain.gateway.ProductCatalogGateway;
import com.kemall.inventory.stock.domain.model.InventoryStock;
import com.kemall.inventory.stock.domain.model.SkuOwnershipView;
import com.kemall.inventory.stock.domain.model.StockKey;
import com.kemall.inventory.stock.domain.service.StockDomainService;
import com.kemall.inventory.stock.domain.repository.StockRepository;
import com.kemall.inventory.warehouse.domain.model.Warehouse;
import com.kemall.inventory.warehouse.domain.model.WarehouseStatus;
import com.kemall.inventory.warehouse.domain.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * 库存写命令应用服务：初始化、入库、调整。
 *
 * <p>并发策略：初始化幂等插入（ON DUPLICATE KEY）；
 * 入库 / 调整为原子条件 UPDATE（行锁 + version 递增），不依赖 JVM 锁，
 * 多实例部署下安全。</p>
 */
@Service
@RequiredArgsConstructor
public class StockCommandAppService {

    /** SKU 归属校验单批上限（与 ProductCatalogGateway Provider 硬上限 200 对齐） */
    private static final int SKU_BATCH_LIMIT = 100;

    private final StockRepository stockRepository;

    private final WarehouseRepository warehouseRepository;

    private final ProductCatalogGateway productCatalogGateway;

    /**
     * 库存初始化（幂等）：同键已存在时返回现有库存，不覆盖数据。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockDetailInfo initialize(long tenantId, long shopId, InitializeStockRequest request) {
        long onHand = request.getOnHandQty() == null ? 0 : request.getOnHandQty();
        long safety = request.getSafetyQty() == null ? 0 : request.getSafetyQty();
        if (onHand < 0 || safety < 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        StockKey key = new StockKey(tenantId, shopId, request.getSkuId(), request.getWarehouseId());
        assertWarehouseUsable(tenantId, shopId, request.getWarehouseId());
        assertSkuUsable(List.of(request.getSkuId()), tenantId, shopId);

        boolean inserted = stockRepository.insertIgnore(
                InventoryStock.builder()
                        .tenantId(tenantId)
                        .shopId(shopId)
                        .skuId(request.getSkuId())
                        .warehouseId(request.getWarehouseId())
                        .onHandQty(onHand)
                        .safetyQty(safety)
                        .build());
        if (!inserted) {
            throw new StockBusinessException(StockErrorCode.STOCK_ALREADY_INITIALIZED);
        }
        return stockRepository.find(key).map(this::toInfo)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_CONCURRENT_MODIFIED));
    }

    /**
     * 入库：实物在库原子累加。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockDetailInfo inbound(long tenantId, long shopId, InboundStockRequest request) {
        long quantity = request.getQuantity() == null ? 0 : request.getQuantity();
        if (quantity <= 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        StockKey key = new StockKey(tenantId, shopId, request.getSkuId(), request.getWarehouseId());
        assertWarehouseUsable(tenantId, shopId, request.getWarehouseId());
        assertSkuUsable(List.of(request.getSkuId()), tenantId, shopId);

        // 先确保库存行存在（幂等初始化为 0），再原子累加
        stockRepository.insertIgnore(InventoryStock.builder()
                .tenantId(tenantId).shopId(shopId)
                .skuId(request.getSkuId()).warehouseId(request.getWarehouseId())
                .onHandQty(0L).safetyQty(0L).build());
        int rows = stockRepository.inboundByQty(key, quantity);
        if (rows == 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_NOT_FOUND);
        }
        return stockRepository.find(key).map(this::toInfo)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_CONCURRENT_MODIFIED));
    }

    /**
     * 库存调整（增量，可正可负）；可用量不足时拒绝。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockDetailInfo adjust(long tenantId, long shopId, AdjustStockRequest request) {
        long delta = request.getDelta() == null ? 0 : request.getDelta();
        if (delta == 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        StockKey key = new StockKey(tenantId, shopId, request.getSkuId(), request.getWarehouseId());
        assertSkuUsable(List.of(request.getSkuId()), tenantId, shopId);

        InventoryStock stock = stockRepository.findForUpdate(key)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_NOT_FOUND));
        // 领域校验：调整后不能透支可用量（预占 + 安全库存）
        stock.qty().adjust(delta);
        int rows = stockRepository.adjustByQty(key, delta);
        if (rows == 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_AVAILABLE_INSUFFICIENT);
        }
        return stockRepository.find(key).map(this::toInfo)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_CONCURRENT_MODIFIED));
    }

    /**
     * 校验仓库存在、同租户同归属且未停用。
     */
    private void assertWarehouseUsable(long tenantId, long shopId, long warehouseId) {
        Warehouse warehouse = warehouseRepository.findById(tenantId, warehouseId)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_NOT_FOUND));
        StockDomainService.assertWarehouseMatches(warehouse, new StockKey(tenantId, shopId, 0, warehouseId));
        if (warehouse.getStatus() == WarehouseStatus.DISABLED) {
            throw new StockBusinessException(StockErrorCode.STOCK_WAREHOUSE_MISMATCH);
        }
    }

    /**
     * 批量校验 SKU 租户归属与店铺经营权限（单次 RPC，fail-close）。
     */
    private void assertSkuUsable(List<Long> skuIds, long tenantId, long shopId) {
        if (skuIds.size() > SKU_BATCH_LIMIT) {
            throw new StockBusinessException(StockErrorCode.STOCK_SKU_BATCH_TOO_LARGE);
        }
        Map<Long, SkuOwnershipView> views = productCatalogGateway.getOwnershipViews(skuIds);
        for (Long skuId : skuIds) {
            StockDomainService.assertSkuUsable(views.get(skuId), tenantId, shopId);
        }
    }

    private StockDetailInfo toInfo(InventoryStock stock) {
        return StockDetailInfo.builder()
                .stockId(stock.getId())
                .tenantId(stock.getTenantId())
                .shopId(stock.getShopId())
                .skuId(stock.getSkuId())
                .warehouseId(stock.getWarehouseId())
                .onHandQty(stock.getOnHandQty())
                .reservedQty(stock.getReservedQty())
                .safetyQty(stock.getSafetyQty())
                .availableQty(stock.available())
                .version(stock.getVersion())
                .createdAt(stock.getCreatedAt())
                .updatedAt(stock.getUpdatedAt())
                .build();
    }
}
