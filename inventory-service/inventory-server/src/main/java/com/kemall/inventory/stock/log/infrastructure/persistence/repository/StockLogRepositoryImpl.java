package com.kemall.inventory.stock.log.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.inventory.stock.log.domain.exception.LogBusinessException;
import com.kemall.inventory.stock.log.domain.exception.LogErrorCode;
import com.kemall.inventory.stock.log.domain.model.StockLog;
import com.kemall.inventory.stock.log.domain.repository.StockLogRepository;
import com.kemall.inventory.stock.log.infrastructure.persistence.entity.StockLogPO;
import com.kemall.inventory.stock.log.infrastructure.persistence.mapper.StockLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 库存流水仓储实现（append-only）。
 */
@Repository
@RequiredArgsConstructor
public class StockLogRepositoryImpl implements StockLogRepository {

    /** 批量追加上限，防 OOM 与超大 SQL */
    private static final int APPEND_BATCH_LIMIT = 100;

    private final StockLogMapper stockLogMapper;

    @Override
    public void append(StockLog log) {
        StockLogPO po = toPO(log);
        if (po.getId() == null) {
            po.setId(IdWorker.getId());
        }
        stockLogMapper.insert(po);
    }

    @Override
    public void appendAll(List<StockLog> logs) {
        if (logs == null || logs.isEmpty()) {
            return;
        }
        if (logs.size() > APPEND_BATCH_LIMIT) {
            throw new LogBusinessException(LogErrorCode.LOG_BATCH_TOO_LARGE);
        }
        List<StockLogPO> pos = logs.stream().map(this::toPO).peek(po -> {
            if (po.getId() == null) {
                po.setId(IdWorker.getId());
            }
        }).toList();
        stockLogMapper.batchInsert(pos);
    }

    @Override
    public List<StockLog> findBySku(long tenantId, long stockShopId, long skuId, long page, long size) {
        return stockLogMapper.selectBySku(tenantId, stockShopId, skuId, size, (page - 1) * size)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public long countBySku(long tenantId, long stockShopId, long skuId) {
        return stockLogMapper.countBySku(tenantId, stockShopId, skuId);
    }

    @Override
    public List<StockLog> findByWarehouse(long tenantId, long warehouseId, long page, long size) {
        return stockLogMapper.selectByWarehouse(tenantId, warehouseId, size, (page - 1) * size)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public long countByWarehouse(long tenantId, long warehouseId) {
        return stockLogMapper.countByWarehouse(tenantId, warehouseId);
    }

    @Override
    public List<StockLog> findByBizNo(long tenantId, long shopId, String bizType, String bizNo) {
        return stockLogMapper.selectByBizNo(tenantId, shopId, bizType, bizNo)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<StockLog> findByOperationNo(long tenantId, String operationNo) {
        return stockLogMapper.selectByOperationNo(tenantId, operationNo)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<StockLog> findByOperationType(long tenantId, String operationType, long page, long size) {
        return stockLogMapper.selectByOperationType(tenantId, operationType, size, (page - 1) * size)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public long countByOperationType(long tenantId, String operationType) {
        return stockLogMapper.countByOperationType(tenantId, operationType);
    }

    @Override
    public List<StockLog> findByOperationResult(long tenantId, int status, long page, long size) {
        return stockLogMapper.selectByOperationResult(tenantId, status, size, (page - 1) * size)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public long countByOperationResult(long tenantId, int status) {
        return stockLogMapper.countByOperationResult(tenantId, status);
    }

    private StockLogPO toPO(StockLog log) {
        StockLogPO po = new StockLogPO();
        po.setId(log.getId());
        po.setTenantId(log.getTenantId());
        po.setShopId(log.getShopId());
        po.setStockShopId(log.getStockShopId());
        po.setOperationId(log.getOperationId());
        po.setOperationNo(log.getOperationNo());
        po.setSkuId(log.getSkuId());
        po.setWarehouseId(log.getWarehouseId());
        po.setBizType(log.getBizType());
        po.setBizNo(log.getBizNo());
        po.setOperationType(log.getOperationType());
        po.setChangeOnHand(log.getChangeOnHand());
        po.setChangeReserved(log.getChangeReserved());
        po.setBeforeOnHand(log.getBeforeOnHand());
        po.setAfterOnHand(log.getAfterOnHand());
        po.setBeforeReserved(log.getBeforeReserved());
        po.setAfterReserved(log.getAfterReserved());
        return po;
    }

    private StockLog toDomain(StockLogPO po) {
        return StockLog.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .stockShopId(po.getStockShopId())
                .operationId(po.getOperationId())
                .operationNo(po.getOperationNo())
                .skuId(po.getSkuId())
                .warehouseId(po.getWarehouseId())
                .bizType(po.getBizType())
                .bizNo(po.getBizNo())
                .operationType(po.getOperationType())
                .changeOnHand(po.getChangeOnHand())
                .changeReserved(po.getChangeReserved())
                .beforeOnHand(po.getBeforeOnHand())
                .afterOnHand(po.getAfterOnHand())
                .beforeReserved(po.getBeforeReserved())
                .afterReserved(po.getAfterReserved())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
