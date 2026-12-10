package com.kemall.inventory.stock.application.service;

import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.inventory.api.dto.stock.BatchStockQueryRequest;
import com.kemall.inventory.api.dto.stock.StockDetailInfo;
import com.kemall.inventory.api.dto.stock.StockSummaryInfo;
import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;
import com.kemall.inventory.stock.domain.model.InventoryStock;
import com.kemall.inventory.stock.domain.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 库存查询应用服务：单 SKU、批量 SKU、按仓库、按店铺。
 *
 * <p>批量查询一条 IN SQL（skuIds 上限 100），分页查询每页上限受 PageQuery 约束，
 * 防止一次加载过多数据导致 OOM。</p>
 */
@Service
@RequiredArgsConstructor
public class StockQueryAppService {

    /** 批量 SKU 查询上限 */
    private static final int SKU_BATCH_LIMIT = 100;

    private final StockRepository stockRepository;

    /**
     * 单 SKU 跨仓库存明细。
     */
    @Transactional(readOnly = true)
    public List<StockDetailInfo> bySku(long tenantId, long shopId, long skuId) {
        return stockRepository.findBySku(tenantId, shopId, skuId).stream().map(this::toInfo).toList();
    }

    /**
     * 批量 SKU 库存查询（返回每仓明细聚合后的 SKU 汇总）。
     */
    @Transactional(readOnly = true)
    public Map<Long, StockSummaryInfo> batchQuery(long tenantId, long shopId, BatchStockQueryRequest request) {
        List<Long> skuIds = request.getSkuIds();
        if (skuIds == null || skuIds.isEmpty() || skuIds.size() > SKU_BATCH_LIMIT) {
            throw new StockBusinessException(StockErrorCode.STOCK_SKU_BATCH_TOO_LARGE);
        }
        // 单条 IN SQL 取回全部明细后内存聚合，避免循环查询
        List<InventoryStock> stocks = stockRepository.findBySkus(tenantId, shopId, skuIds);
        Map<Long, List<InventoryStock>> grouped = new LinkedHashMap<>();
        for (InventoryStock stock : stocks) {
            grouped.computeIfAbsent(stock.getSkuId(), k -> new ArrayList<>()).add(stock);
        }
        Map<Long, StockSummaryInfo> result = new LinkedHashMap<>();
        for (Long skuId : skuIds.stream().distinct().toList()) {
            result.put(skuId, summarize(skuId, grouped.getOrDefault(skuId, List.of())));
        }
        return result;
    }

    /**
     * 按仓库分页查询库存。
     */
    @Transactional(readOnly = true)
    public PageResult<StockDetailInfo> byWarehouse(long tenantId, long shopId, long warehouseId,
                                                   PageQuery pageQuery) {
        long total = stockRepository.countByWarehouse(tenantId, shopId, warehouseId);
        List<StockDetailInfo> records = stockRepository
                .findByWarehouse(tenantId, shopId, warehouseId, pageQuery.page(), pageQuery.size())
                .stream().map(this::toInfo).toList();
        return PageResult.of(records, total, pageQuery.page(), pageQuery.size());
    }

    /**
     * 按店铺分页查询库存。
     */
    @Transactional(readOnly = true)
    public PageResult<StockDetailInfo> byShop(long tenantId, long shopId, PageQuery pageQuery) {
        long total = stockRepository.countByShop(tenantId, shopId);
        List<StockDetailInfo> records = stockRepository
                .findByShop(tenantId, shopId, pageQuery.page(), pageQuery.size())
                .stream().map(this::toInfo).toList();
        return PageResult.of(records, total, pageQuery.page(), pageQuery.size());
    }

    // -------------------- C 端：店铺可见口径（店铺级 + 同租户共享级） --------------------

    /**
     * 单 SKU 店铺可见库存跨仓明细（C 端，归属校验由 RPC 入口完成）。
     */
    @Transactional(readOnly = true)
    public List<StockDetailInfo> visibleBySku(long tenantId, long shopId, long skuId) {
        return stockRepository.findVisibleBySku(tenantId, shopId, skuId).stream().map(this::toInfo).toList();
    }

    /**
     * 批量 SKU 店铺可见库存汇总（C 端，skuIds ≤100）。
     */
    @Transactional(readOnly = true)
    public Map<Long, StockSummaryInfo> visibleBatchQuery(long tenantId, long shopId, List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty() || skuIds.size() > SKU_BATCH_LIMIT) {
            throw new StockBusinessException(StockErrorCode.STOCK_SKU_BATCH_TOO_LARGE);
        }
        List<InventoryStock> stocks = stockRepository.findVisibleBySkus(tenantId, shopId, skuIds);
        Map<Long, List<InventoryStock>> grouped = new LinkedHashMap<>();
        for (InventoryStock stock : stocks) {
            grouped.computeIfAbsent(stock.getSkuId(), k -> new ArrayList<>()).add(stock);
        }
        Map<Long, StockSummaryInfo> result = new LinkedHashMap<>();
        for (Long skuId : skuIds.stream().distinct().toList()) {
            result.put(skuId, summarize(skuId, grouped.getOrDefault(skuId, List.of())));
        }
        return result;
    }

    private StockSummaryInfo summarize(long skuId, List<InventoryStock> stocks) {
        long onHand = 0;
        long reserved = 0;
        long safety = 0;
        long available = 0;
        for (InventoryStock stock : stocks) {
            onHand += stock.getOnHandQty() == null ? 0 : stock.getOnHandQty();
            reserved += stock.getReservedQty() == null ? 0 : stock.getReservedQty();
            safety += stock.getSafetyQty() == null ? 0 : stock.getSafetyQty();
            available += stock.available();
        }
        return StockSummaryInfo.builder()
                .skuId(skuId)
                .onHandQty(onHand)
                .reservedQty(reserved)
                .safetyQty(safety)
                .availableQty(available)
                .warehouseCount(stocks.size())
                .build();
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
