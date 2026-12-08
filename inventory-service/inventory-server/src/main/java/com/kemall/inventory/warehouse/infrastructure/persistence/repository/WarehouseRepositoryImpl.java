package com.kemall.inventory.warehouse.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kemall.common.contract.result.PageResult;
import com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException;
import com.kemall.inventory.warehouse.domain.exception.WarehouseErrorCode;
import com.kemall.inventory.warehouse.domain.model.Warehouse;
import com.kemall.inventory.warehouse.domain.model.WarehouseQuery;
import com.kemall.inventory.warehouse.domain.model.WarehouseStatus;
import com.kemall.inventory.warehouse.domain.model.WarehouseType;
import com.kemall.inventory.warehouse.domain.repository.WarehouseRepository;
import com.kemall.inventory.warehouse.infrastructure.persistence.entity.WarehousePO;
import com.kemall.inventory.warehouse.infrastructure.persistence.mapper.WarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 仓库聚合根仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class WarehouseRepositoryImpl implements WarehouseRepository {

    private final WarehouseMapper warehouseMapper;

    @Override
    public Optional<Warehouse> findById(long tenantId, long warehouseId) {
        WarehousePO po = warehouseMapper.selectOne(Wrappers.<WarehousePO>lambdaQuery()
                .eq(WarehousePO::getTenantId, tenantId)
                .eq(WarehousePO::getId, warehouseId));
        return Optional.ofNullable(po).map(this::toDomain);
    }

    @Override
    public Optional<Warehouse> findOwned(long tenantId, long shopId, long warehouseId) {
        WarehousePO po = warehouseMapper.selectOne(Wrappers.<WarehousePO>lambdaQuery()
                .eq(WarehousePO::getTenantId, tenantId)
                .eq(WarehousePO::getShopId, shopId)
                .eq(WarehousePO::getId, warehouseId));
        return Optional.ofNullable(po).map(this::toDomain);
    }

    @Override
    public void insert(Warehouse warehouse) {
        WarehousePO po = toPO(warehouse);
        try {
            warehouseMapper.insert(po);
        } catch (DuplicateKeyException e) {
            throw new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_CODE_DUPLICATE);
        }
        warehouse.setId(po.getId());
        warehouse.setCreatedAt(po.getCreatedAt());
        warehouse.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public void update(Warehouse warehouse) {
        LocalDateTime now = LocalDateTime.now();
        int rows = warehouseMapper.update(null, Wrappers.<WarehousePO>lambdaUpdate()
                .eq(WarehousePO::getId, warehouse.getId())
                .eq(WarehousePO::getTenantId, warehouse.getTenantId())
                .eq(WarehousePO::getShopId, warehouse.getShopId())
                .set(WarehousePO::getWarehouseName, warehouse.getWarehouseName())
                .set(WarehousePO::getWarehouseType, warehouse.getWarehouseType().code())
                .set(WarehousePO::getAddressJson, warehouse.getAddressJson())
                .set(WarehousePO::getContactName, warehouse.getContactName())
                .set(WarehousePO::getContactPhone, warehouse.getContactPhone())
                .set(WarehousePO::getStatus, warehouse.getStatus().code())
                .set(WarehousePO::getUpdatedAt, now));
        if (rows == 0) {
            throw new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_NOT_FOUND);
        }
        warehouse.setUpdatedAt(now);
    }

    @Override
    public PageResult<Warehouse> findPage(WarehouseQuery query, long page, long size) {
        LambdaQueryWrapper<WarehousePO> wrapper = Wrappers.<WarehousePO>lambdaQuery()
                .eq(WarehousePO::getTenantId, query.tenantId())
                .eq(WarehousePO::getShopId, query.shopId());
        if (query.warehouseType() != null) {
            wrapper.eq(WarehousePO::getWarehouseType, query.warehouseType().code());
        }
        if (query.status() != null) {
            wrapper.eq(WarehousePO::getStatus, query.status().code());
        }
        if (query.keyword() != null && !query.keyword().isBlank()) {
            String keyword = query.keyword().trim();
            wrapper.and(w -> w.like(WarehousePO::getWarehouseName, keyword)
                    .or()
                    .like(WarehousePO::getWarehouseCode, keyword));
        }
        wrapper.orderByDesc(WarehousePO::getId);

        Page<WarehousePO> pageResult = new Page<>(page, size);
        warehouseMapper.selectPage(pageResult, wrapper);
        List<Warehouse> records = pageResult.getRecords().stream().map(this::toDomain).toList();
        return PageResult.of(records, pageResult.getTotal(), page, size);
    }

    private Warehouse toDomain(WarehousePO po) {
        return Warehouse.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .warehouseCode(po.getWarehouseCode())
                .warehouseName(po.getWarehouseName())
                .warehouseType(WarehouseType.of(po.getWarehouseType()))
                .addressJson(po.getAddressJson())
                .contactName(po.getContactName())
                .contactPhone(po.getContactPhone())
                .status(WarehouseStatus.of(po.getStatus()))
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private WarehousePO toPO(Warehouse warehouse) {
        WarehousePO po = new WarehousePO();
        po.setId(warehouse.getId());
        po.setTenantId(warehouse.getTenantId());
        po.setShopId(warehouse.getShopId());
        po.setWarehouseCode(warehouse.getWarehouseCode());
        po.setWarehouseName(warehouse.getWarehouseName());
        po.setWarehouseType(warehouse.getWarehouseType().code());
        po.setAddressJson(warehouse.getAddressJson());
        po.setContactName(warehouse.getContactName());
        po.setContactPhone(warehouse.getContactPhone());
        po.setStatus(warehouse.getStatus().code());
        return po;
    }
}
