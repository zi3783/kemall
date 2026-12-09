package com.kemall.inventory.stock.log.application.service;

import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.inventory.api.dto.stock.StockLogInfo;
import com.kemall.inventory.stock.log.domain.model.StockLog;
import com.kemall.inventory.stock.log.domain.repository.StockLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 库存流水查询应用服务。
 */
@Service
@RequiredArgsConstructor
public class StockLogAppService {

    private final StockLogRepository stockLogRepository;

    @Transactional(readOnly = true)
    public PageResult<StockLogInfo> bySku(long tenantId, long stockShopId, long skuId, PageQuery pageQuery) {
        long total = stockLogRepository.countBySku(tenantId, stockShopId, skuId);
        List<StockLogInfo> records = stockLogRepository
                .findBySku(tenantId, stockShopId, skuId, pageQuery.page(), pageQuery.size())
                .stream().map(this::toInfo).toList();
        return PageResult.of(records, total, pageQuery.page(), pageQuery.size());
    }

    @Transactional(readOnly = true)
    public PageResult<StockLogInfo> byWarehouse(long tenantId, long warehouseId, PageQuery pageQuery) {
        long total = stockLogRepository.countByWarehouse(tenantId, warehouseId);
        List<StockLogInfo> records = stockLogRepository
                .findByWarehouse(tenantId, warehouseId, pageQuery.page(), pageQuery.size())
                .stream().map(this::toInfo).toList();
        return PageResult.of(records, total, pageQuery.page(), pageQuery.size());
    }

    @Transactional(readOnly = true)
    public List<StockLogInfo> byBizNo(long tenantId, long shopId, String bizType, String bizNo) {
        return stockLogRepository.findByBizNo(tenantId, shopId, bizType, bizNo)
                .stream().map(this::toInfo).toList();
    }

    @Transactional(readOnly = true)
    public List<StockLogInfo> byOperationNo(long tenantId, String operationNo) {
        return stockLogRepository.findByOperationNo(tenantId, operationNo)
                .stream().map(this::toInfo).toList();
    }

    @Transactional(readOnly = true)
    public PageResult<StockLogInfo> byOperationType(long tenantId, String operationType, PageQuery pageQuery) {
        long total = stockLogRepository.countByOperationType(tenantId, operationType);
        List<StockLogInfo> records = stockLogRepository
                .findByOperationType(tenantId, operationType, pageQuery.page(), pageQuery.size())
                .stream().map(this::toInfo).toList();
        return PageResult.of(records, total, pageQuery.page(), pageQuery.size());
    }

    @Transactional(readOnly = true)
    public PageResult<StockLogInfo> byOperationResult(long tenantId, int status, PageQuery pageQuery) {
        long total = stockLogRepository.countByOperationResult(tenantId, status);
        List<StockLogInfo> records = stockLogRepository
                .findByOperationResult(tenantId, status, pageQuery.page(), pageQuery.size())
                .stream().map(this::toInfo).toList();
        return PageResult.of(records, total, pageQuery.page(), pageQuery.size());
    }

    private StockLogInfo toInfo(StockLog log) {
        return StockLogInfo.builder()
                .id(log.getId())
                .tenantId(log.getTenantId())
                .shopId(log.getShopId())
                .stockShopId(log.getStockShopId())
                .operationId(log.getOperationId())
                .operationNo(log.getOperationNo())
                .skuId(log.getSkuId())
                .warehouseId(log.getWarehouseId())
                .bizType(log.getBizType())
                .bizNo(log.getBizNo())
                .operationType(log.getOperationType())
                .changeOnHand(log.getChangeOnHand())
                .changeReserved(log.getChangeReserved())
                .beforeOnHand(log.getBeforeOnHand())
                .afterOnHand(log.getAfterOnHand())
                .beforeReserved(log.getBeforeReserved())
                .afterReserved(log.getAfterReserved())
                .createdAt(log.getCreatedAt())
                .build();
    }
}
