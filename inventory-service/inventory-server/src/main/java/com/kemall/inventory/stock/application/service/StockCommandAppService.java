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
     *
     * @param operatingShopId 操作店铺（登录上下文，0=租户级）
     * @return 变更后明细 + 变更前快照（初始化前为 0）+ 库存归属
     */
    @Transactional(rollbackFor = Exception.class)
    public StockMutationResult initialize(long tenantId, long operatingShopId, InitializeStockRequest request) {
        long onHand = request.getOnHandQty() == null ? 0 : request.getOnHandQty();
        long safety = request.getSafetyQty() == null ? 0 : request.getSafetyQty();
        if (onHand < 0 || safety < 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        Warehouse warehouse = requireOperableWarehouse(tenantId, operatingShopId, request.getWarehouseId());
        long stockShopId = stockOwnerOf(warehouse);
        StockKey key = new StockKey(tenantId, stockShopId, request.getSkuId(), request.getWarehouseId());
        assertSkuUsable(List.of(request.getSkuId()), tenantId, stockShopId);

        boolean inserted = stockRepository.insertIgnore(
                InventoryStock.builder()
                        .tenantId(tenantId)
                        .shopId(stockShopId)
                        .skuId(request.getSkuId())
                        .warehouseId(request.getWarehouseId())
                        .onHandQty(onHand)
                        .safetyQty(safety)
                        .build());
        if (!inserted) {
            throw new StockBusinessException(StockErrorCode.STOCK_ALREADY_INITIALIZED);
        }
        StockDetailInfo after = stockRepository.find(key).map(this::toInfo)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_CONCURRENT_MODIFIED));
        // 初始化前库存为 0
        return new StockMutationResult(after, 0L, 0L, stockShopId);
    }

    /**
     * 入库：实物在库原子累加。
     *
     * @param operatingShopId 操作店铺（登录上下文，0=租户级）
     * @return 变更后明细 + 变更前快照 + 库存归属
     */
    @Transactional(rollbackFor = Exception.class)
    public StockMutationResult inbound(long tenantId, long operatingShopId, InboundStockRequest request) {
        long quantity = request.getQuantity() == null ? 0 : request.getQuantity();
        if (quantity <= 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        Warehouse warehouse = requireOperableWarehouse(tenantId, operatingShopId, request.getWarehouseId());
        long stockShopId = stockOwnerOf(warehouse);
        StockKey key = new StockKey(tenantId, stockShopId, request.getSkuId(), request.getWarehouseId());
        assertSkuUsable(List.of(request.getSkuId()), tenantId, stockShopId);

        // 先确保库存行存在（幂等初始化为 0），再加行锁取变更前快照，最后原子累加
        stockRepository.insertIgnore(InventoryStock.builder()
                .tenantId(tenantId).shopId(stockShopId)
                .skuId(request.getSkuId()).warehouseId(request.getWarehouseId())
                .onHandQty(0L).safetyQty(0L).build());
        InventoryStock before = stockRepository.findForUpdate(key)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_NOT_FOUND));
        int rows = stockRepository.inboundByQty(key, quantity);
        if (rows == 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_NOT_FOUND);
        }
        StockDetailInfo after = stockRepository.find(key).map(this::toInfo)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_CONCURRENT_MODIFIED));
        return new StockMutationResult(after,
                before.getOnHandQty() == null ? 0 : before.getOnHandQty(),
                before.getReservedQty() == null ? 0 : before.getReservedQty(),
                stockShopId);
    }

    /**
     * 库存调整（增量，可正可负）；可用量不足时拒绝。
     *
     * @param operatingShopId 操作店铺（登录上下文，0=租户级）
     * @return 变更后明细 + 变更前快照 + 库存归属
     */
    @Transactional(rollbackFor = Exception.class)
    public StockMutationResult adjust(long tenantId, long operatingShopId, AdjustStockRequest request) {
        long delta = request.getDelta() == null ? 0 : request.getDelta();
        if (delta == 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        Warehouse warehouse = requireOperableWarehouse(tenantId, operatingShopId, request.getWarehouseId());
        long stockShopId = stockOwnerOf(warehouse);
        StockKey key = new StockKey(tenantId, stockShopId, request.getSkuId(), request.getWarehouseId());
        assertSkuUsable(List.of(request.getSkuId()), tenantId, stockShopId);

        InventoryStock before = stockRepository.findForUpdate(key)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_NOT_FOUND));
        // 领域校验：调整后不能透支可用量（预占 + 安全库存）
        before.qty().adjust(delta);
        int rows = stockRepository.adjustByQty(key, delta);
        if (rows == 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_AVAILABLE_INSUFFICIENT);
        }
        StockDetailInfo after = stockRepository.find(key).map(this::toInfo)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_CONCURRENT_MODIFIED));
        return new StockMutationResult(after,
                before.getOnHandQty() == null ? 0 : before.getOnHandQty(),
                before.getReservedQty() == null ? 0 : before.getReservedQty(),
                stockShopId);
    }

    /**
     * 加载并校验仓库：必须存在、同租户、可被当前操作作用域使用、未停用。
     *
     * <p>租户级用户（operatingShopId=0）使用租户共享仓；店铺级用户使用自有仓。</p>
     */
    private Warehouse requireOperableWarehouse(long tenantId, long operatingShopId, long warehouseId) {
        Warehouse warehouse = warehouseRepository.findById(tenantId, warehouseId)
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_NOT_FOUND));
        StockDomainService.assertWarehouseOperable(warehouse, tenantId, operatingShopId);
        if (warehouse.getStatus() == WarehouseStatus.DISABLED) {
            throw new StockBusinessException(StockErrorCode.STOCK_WAREHOUSE_MISMATCH);
        }
        return warehouse;
    }

    /**
     * 库存归属店铺：以仓库归属为准（0=租户共享）。
     */
    private long stockOwnerOf(Warehouse warehouse) {
        return warehouse.getShopId() == null ? 0L : warehouse.getShopId();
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
