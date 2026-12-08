package com.kemall.inventory.warehouse.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.inventory.api.dto.warehouse.ChangeWarehouseStatusRequest;
import com.kemall.inventory.api.dto.warehouse.CreateWarehouseRequest;
import com.kemall.inventory.api.dto.warehouse.UpdateWarehouseRequest;
import com.kemall.inventory.api.dto.warehouse.WarehouseInfo;
import com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException;
import com.kemall.inventory.warehouse.domain.exception.WarehouseErrorCode;
import com.kemall.inventory.warehouse.domain.model.Warehouse;
import com.kemall.inventory.warehouse.domain.model.WarehouseQuery;
import com.kemall.inventory.warehouse.domain.model.WarehouseStatus;
import com.kemall.inventory.warehouse.domain.model.WarehouseType;
import com.kemall.inventory.warehouse.domain.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 仓库应用服务：创建、编辑、启停、详情、分页列表。
 */
@Service
@RequiredArgsConstructor
public class WarehouseAppService {

    private final WarehouseRepository warehouseRepository;

    private final ObjectMapper objectMapper;

    /**
     * 创建仓库；归属店铺取自当前作用域（0 表示租户共享）。
     */
    @Transactional(rollbackFor = Exception.class)
    public WarehouseInfo create(long tenantId, long shopId, CreateWarehouseRequest request) {
        Warehouse warehouse = Warehouse.builder()
                .tenantId(tenantId)
                .shopId(shopId)
                .warehouseCode(request.getWarehouseCode().trim())
                .warehouseName(request.getWarehouseName().trim())
                .warehouseType(WarehouseType.of(request.getWarehouseType()))
                .addressJson(normalizeAddress(request.getAddressJson()))
                .contactName(request.getContactName())
                .contactPhone(request.getContactPhone())
                .status(WarehouseStatus.ENABLED)
                .build();
        warehouseRepository.insert(warehouse);
        return toInfo(warehouse);
    }

    /**
     * 编辑仓库基础信息；字段为 null 表示不修改。
     */
    @Transactional(rollbackFor = Exception.class)
    public WarehouseInfo update(long tenantId, long shopId, long warehouseId, UpdateWarehouseRequest request) {
        Warehouse warehouse = warehouseRepository.findOwned(tenantId, shopId, warehouseId)
                .orElseThrow(() -> new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_NOT_FOUND));

        String warehouseName = request.getWarehouseName() == null
                ? warehouse.getWarehouseName() : request.getWarehouseName().trim();
        WarehouseType warehouseType = request.getWarehouseType() == null
                ? warehouse.getWarehouseType() : WarehouseType.of(request.getWarehouseType());
        String addressJson = request.getAddressJson() == null
                ? warehouse.getAddressJson() : normalizeAddress(request.getAddressJson());
        String contactName = request.getContactName() == null
                ? warehouse.getContactName() : request.getContactName();
        String contactPhone = request.getContactPhone() == null
                ? warehouse.getContactPhone() : request.getContactPhone();

        warehouse.updateProfile(warehouseName, warehouseType, addressJson, contactName, contactPhone);
        warehouseRepository.update(warehouse);
        return toInfo(warehouse);
    }

    /**
     * 启用 / 停用仓库。
     */
    @Transactional(rollbackFor = Exception.class)
    public WarehouseInfo changeStatus(long tenantId, long shopId, long warehouseId,
                                      ChangeWarehouseStatusRequest request) {
        Warehouse warehouse = warehouseRepository.findOwned(tenantId, shopId, warehouseId)
                .orElseThrow(() -> new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_NOT_FOUND));
        WarehouseStatus status = WarehouseStatus.of(request.getStatus());
        if (status == WarehouseStatus.ENABLED) {
            warehouse.enable();
        } else {
            warehouse.disable();
        }
        warehouseRepository.update(warehouse);
        return toInfo(warehouse);
    }

    /**
     * 仓库详情。
     */
    @Transactional(readOnly = true)
    public WarehouseInfo detail(long tenantId, long shopId, long warehouseId) {
        return warehouseRepository.findOwned(tenantId, shopId, warehouseId)
                .map(this::toInfo)
                .orElseThrow(() -> new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_NOT_FOUND));
    }

    /**
     * 仓库分页列表。
     */
    @Transactional(readOnly = true)
    public PageResult<WarehouseInfo> page(long tenantId,
                                          long shopId,
                                          Integer warehouseType,
                                          Integer status,
                                          String keyword,
                                          PageQuery pageQuery) {
        WarehouseType type = warehouseType == null ? null : WarehouseType.of(warehouseType);
        WarehouseStatus warehouseStatus = status == null ? null : WarehouseStatus.of(status);
        WarehouseQuery query = new WarehouseQuery(tenantId, shopId, type, warehouseStatus, keyword);
        PageResult<Warehouse> result = warehouseRepository.findPage(query, pageQuery.page(), pageQuery.size());
        return PageResult.of(
                result.getRecords().stream().map(this::toInfo).toList(),
                result.getTotal(),
                result.getPage(),
                result.getSize());
    }

    /**
     * 空字符串视为清空；非空必须是合法 JSON。
     */
    private String normalizeAddress(String addressJson) {
        if (addressJson == null || addressJson.isBlank()) {
            return null;
        }
        try {
            objectMapper.readTree(addressJson);
        } catch (JsonProcessingException e) {
            throw new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_ADDRESS_INVALID);
        }
        return addressJson;
    }

    private WarehouseInfo toInfo(Warehouse warehouse) {
        return WarehouseInfo.builder()
                .warehouseId(warehouse.getId())
                .tenantId(warehouse.getTenantId())
                .shopId(warehouse.getShopId())
                .warehouseCode(warehouse.getWarehouseCode())
                .warehouseName(warehouse.getWarehouseName())
                .warehouseType(warehouse.getWarehouseType() == null ? null : warehouse.getWarehouseType().code())
                .addressJson(warehouse.getAddressJson())
                .contactName(warehouse.getContactName())
                .contactPhone(warehouse.getContactPhone())
                .status(warehouse.getStatus() == null ? null : warehouse.getStatus().code())
                .createdAt(warehouse.getCreatedAt())
                .updatedAt(warehouse.getUpdatedAt())
                .build();
    }
}
