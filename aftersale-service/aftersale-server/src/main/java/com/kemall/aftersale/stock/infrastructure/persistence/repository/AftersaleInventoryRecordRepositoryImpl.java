package com.kemall.aftersale.stock.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.aftersale.stock.domain.model.AftersaleInventoryRecord;
import com.kemall.aftersale.stock.domain.model.InventoryOperationType;
import com.kemall.aftersale.stock.domain.model.InventoryRecordStatus;
import com.kemall.aftersale.stock.domain.repository.AftersaleInventoryRecordRepository;
import com.kemall.aftersale.stock.infrastructure.persistence.entity.AftersaleInventoryRecordPO;
import com.kemall.aftersale.stock.infrastructure.persistence.mapper.AftersaleInventoryRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 售后库存操作关联仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class AftersaleInventoryRecordRepositoryImpl implements AftersaleInventoryRecordRepository {

    private final AftersaleInventoryRecordMapper recordMapper;

    @Override
    public void save(AftersaleInventoryRecord record) {
        recordMapper.insert(toPO(record));
    }

    @Override
    public void update(AftersaleInventoryRecord record) {
        recordMapper.updateById(toPO(record));
    }

    @Override
    public Optional<AftersaleInventoryRecord> findByOperationNo(long tenantId, String inventoryOperationNo) {
        AftersaleInventoryRecordPO po = recordMapper.selectOne(new LambdaQueryWrapper<AftersaleInventoryRecordPO>()
                .eq(AftersaleInventoryRecordPO::getTenantId, tenantId)
                .eq(AftersaleInventoryRecordPO::getInventoryOperationNo, inventoryOperationNo));
        return Optional.ofNullable(po).map(this::toDomain);
    }

    @Override
    public List<AftersaleInventoryRecord> findByAftersale(long tenantId, long shopId, long aftersaleId) {
        return recordMapper.selectList(new LambdaQueryWrapper<AftersaleInventoryRecordPO>()
                        .eq(AftersaleInventoryRecordPO::getTenantId, tenantId)
                        .eq(AftersaleInventoryRecordPO::getShopId, shopId)
                        .eq(AftersaleInventoryRecordPO::getAftersaleId, aftersaleId)
                        .orderByAsc(AftersaleInventoryRecordPO::getCreatedAt))
                .stream().map(this::toDomain).toList();
    }

    private AftersaleInventoryRecordPO toPO(AftersaleInventoryRecord record) {
        AftersaleInventoryRecordPO po = new AftersaleInventoryRecordPO();
        po.setId(record.getId() == null ? IdWorker.getId() : record.getId());
        po.setTenantId(record.getTenantId());
        po.setShopId(record.getShopId());
        po.setAftersaleId(record.getAftersaleId());
        po.setAftersaleItemId(record.getAftersaleItemId());
        po.setInventoryOperationNo(record.getInventoryOperationNo());
        po.setOperationType(record.getOperationType() == null ? null : record.getOperationType().code());
        po.setSkuId(record.getSkuId());
        po.setWarehouseId(record.getWarehouseId());
        po.setStockOwnerShopId(record.getStockOwnerShopId());
        po.setQuantity(record.getQuantity());
        po.setStatus(record.getStatus() == null ? null : record.getStatus().code());
        po.setFailureReason(record.getFailureReason());
        po.setCompletedAt(record.getCompletedAt());
        return po;
    }

    private AftersaleInventoryRecord toDomain(AftersaleInventoryRecordPO po) {
        return AftersaleInventoryRecord.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .aftersaleItemId(po.getAftersaleItemId())
                .inventoryOperationNo(po.getInventoryOperationNo())
                .operationType(InventoryOperationType.fromCode(po.getOperationType()))
                .skuId(po.getSkuId())
                .warehouseId(po.getWarehouseId())
                .stockOwnerShopId(po.getStockOwnerShopId())
                .quantity(po.getQuantity())
                .status(InventoryRecordStatus.fromCode(po.getStatus()))
                .failureReason(po.getFailureReason())
                .completedAt(po.getCompletedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
