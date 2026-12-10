package com.kemall.inventory.stock.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;
import com.kemall.inventory.stock.domain.model.InventoryStock;
import com.kemall.inventory.stock.domain.model.StockKey;
import com.kemall.inventory.stock.domain.repository.StockRepository;
import com.kemall.inventory.stock.infrastructure.persistence.entity.InventoryStockPO;
import com.kemall.inventory.stock.infrastructure.persistence.mapper.InventoryStockMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 库存聚合根仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class InventoryStockRepositoryImpl implements StockRepository {

    private final InventoryStockMapper stockMapper;

    @Override
    public Optional<InventoryStock> find(StockKey key) {
        return Optional.ofNullable(stockMapper.selectByKey(
                key.tenantId(), key.shopId(), key.skuId(), key.warehouseId())).map(this::toDomain);
    }

    @Override
    public Optional<InventoryStock> findForUpdate(StockKey key) {
        return Optional.ofNullable(stockMapper.selectByKeyForUpdate(
                key.tenantId(), key.shopId(), key.skuId(), key.warehouseId())).map(this::toDomain);
    }

    @Override
    public Optional<InventoryStock> findById(long tenantId, long stockId) {
        InventoryStockPO po = stockMapper.selectOne(Wrappers.<InventoryStockPO>lambdaQuery()
                .eq(InventoryStockPO::getTenantId, tenantId)
                .eq(InventoryStockPO::getId, stockId));
        return Optional.ofNullable(po).map(this::toDomain);
    }

    @Override
    public boolean insertIgnore(InventoryStock stock) {
        StockKey key = keyOf(stock);
        int inserted = stockMapper.insertIgnore(
                stock.getId() == null ? IdWorker.getId() : stock.getId(),
                key.tenantId(), key.shopId(), key.skuId(), key.warehouseId(),
                stock.getOnHandQty() == null ? 0 : stock.getOnHandQty(),
                stock.getSafetyQty() == null ? 0 : stock.getSafetyQty());
        return inserted > 0;
    }

    @Override
    public int inboundByQty(StockKey key, long quantity) {
        return stockMapper.inboundByQty(key.tenantId(), key.shopId(), key.skuId(), key.warehouseId(), quantity);
    }

    @Override
    public int adjustByQty(StockKey key, long delta) {
        return stockMapper.adjustByQty(key.tenantId(), key.shopId(), key.skuId(), key.warehouseId(), delta);
    }

    @Override
    public int reserveByQty(StockKey key, long quantity) {
        return stockMapper.reserveByQty(key.tenantId(), key.shopId(), key.skuId(), key.warehouseId(), quantity);
    }

    @Override
    public int deductByQty(StockKey key, long quantity) {
        return stockMapper.deductByQty(key.tenantId(), key.shopId(), key.skuId(), key.warehouseId(), quantity);
    }

    @Override
    public int releaseByQty(StockKey key, long quantity) {
        return stockMapper.releaseByQty(key.tenantId(), key.shopId(), key.skuId(), key.warehouseId(), quantity);
    }

    @Override
    public List<InventoryStock> findByWarehousesAndSkus(long tenantId, List<Long> warehouseIds, List<Long> skuIds) {
        if (warehouseIds == null || warehouseIds.isEmpty() || skuIds == null || skuIds.isEmpty()) {
            return List.of();
        }
        return stockMapper.selectByWarehousesAndSkus(tenantId,
                        warehouseIds.stream().distinct().toList(),
                        skuIds.stream().distinct().toList())
                .stream().map(this::toDomain).toList();
    }

    @Override
    public int updateSafetyWithVersion(InventoryStock stock) {
        int rows = stockMapper.updateSafetyWithVersion(
                stock.getTenantId(), stock.getId(), stock.getSafetyQty(), stock.getVersion());
        if (rows == 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_CONCURRENT_MODIFIED);
        }
        stock.setVersion(stock.getVersion() + 1);
        return rows;
    }

    @Override
    public List<InventoryStock> findBySkus(long tenantId, long shopId, List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return List.of();
        }
        return stockMapper.selectBySkus(tenantId, shopId, skuIds.stream().distinct().toList())
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<InventoryStock> findBySku(long tenantId, long shopId, long skuId) {
        return stockMapper.selectBySku(tenantId, shopId, skuId).stream().map(this::toDomain).toList();
    }

    @Override
    public List<InventoryStock> findVisibleBySku(long tenantId, long shopId, long skuId) {
        return stockMapper.selectVisibleBySku(tenantId, shopId, skuId).stream().map(this::toDomain).toList();
    }

    @Override
    public List<InventoryStock> findVisibleBySkus(long tenantId, long shopId, List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return List.of();
        }
        return stockMapper.selectVisibleBySkus(tenantId, shopId, skuIds.stream().distinct().toList())
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<InventoryStock> findByWarehouse(long tenantId, long shopId, long warehouseId,
                                                long page, long size) {
        return stockMapper.selectList(Wrappers.<InventoryStockPO>lambdaQuery()
                        .eq(InventoryStockPO::getTenantId, tenantId)
                        .eq(InventoryStockPO::getShopId, shopId)
                        .eq(InventoryStockPO::getWarehouseId, warehouseId)
                        .orderByAsc(InventoryStockPO::getSkuId)
                        .last("LIMIT " + size + " OFFSET " + (page - 1) * size))
                .stream().map(this::toDomain).toList();
    }

    @Override
    public long countByWarehouse(long tenantId, long shopId, long warehouseId) {
        return stockMapper.selectCount(Wrappers.<InventoryStockPO>lambdaQuery()
                .eq(InventoryStockPO::getTenantId, tenantId)
                .eq(InventoryStockPO::getShopId, shopId)
                .eq(InventoryStockPO::getWarehouseId, warehouseId));
    }

    @Override
    public List<InventoryStock> findByShop(long tenantId, long shopId, long page, long size) {
        return stockMapper.selectList(Wrappers.<InventoryStockPO>lambdaQuery()
                        .eq(InventoryStockPO::getTenantId, tenantId)
                        .eq(InventoryStockPO::getShopId, shopId)
                        .orderByAsc(InventoryStockPO::getSkuId)
                        .orderByAsc(InventoryStockPO::getWarehouseId)
                        .last("LIMIT " + size + " OFFSET " + (page - 1) * size))
                .stream().map(this::toDomain).toList();
    }

    @Override
    public long countByShop(long tenantId, long shopId) {
        return stockMapper.selectCount(Wrappers.<InventoryStockPO>lambdaQuery()
                .eq(InventoryStockPO::getTenantId, tenantId)
                .eq(InventoryStockPO::getShopId, shopId));
    }

    private StockKey keyOf(InventoryStock stock) {
        return new StockKey(stock.getTenantId(), stock.getShopId(), stock.getSkuId(), stock.getWarehouseId());
    }

    private InventoryStock toDomain(InventoryStockPO po) {
        return InventoryStock.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .skuId(po.getSkuId())
                .warehouseId(po.getWarehouseId())
                .onHandQty(po.getOnHandQty())
                .reservedQty(po.getReservedQty())
                .safetyQty(po.getSafetyQty())
                .version(po.getVersion())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
