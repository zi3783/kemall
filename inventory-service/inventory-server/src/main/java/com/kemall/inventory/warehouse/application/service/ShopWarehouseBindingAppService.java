package com.kemall.inventory.warehouse.application.service;

import com.kemall.inventory.api.dto.warehouse.BindWarehouseRequest;
import com.kemall.inventory.api.dto.warehouse.BindingInfo;
import com.kemall.inventory.api.dto.warehouse.ShopWarehouseInfo;
import com.kemall.inventory.api.dto.warehouse.UpdateBindingPriorityRequest;
import com.kemall.inventory.warehouse.domain.exception.BindingErrorCode;
import com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException;
import com.kemall.inventory.warehouse.domain.exception.WarehouseErrorCode;
import com.kemall.inventory.warehouse.domain.model.BindingStatus;
import com.kemall.inventory.warehouse.domain.model.ShopWarehouseBinding;
import com.kemall.inventory.warehouse.domain.model.ShopWarehouseView;
import com.kemall.inventory.warehouse.domain.model.Warehouse;
import com.kemall.inventory.warehouse.domain.model.WarehouseStatus;
import com.kemall.inventory.warehouse.domain.repository.ShopWarehouseBindingRepository;
import com.kemall.inventory.warehouse.domain.repository.WarehouseRepository;
import com.kemall.inventory.warehouse.domain.service.WarehouseDomainService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 店铺仓库绑定应用服务：绑定、解绑、默认仓、优先级、可用 / 默认查询。
 */
@Service
@RequiredArgsConstructor
public class ShopWarehouseBindingAppService {

    /** 默认优先级 */
    private static final int DEFAULT_PRIORITY = 100;

    private final ShopWarehouseBindingRepository bindingRepository;

    private final WarehouseRepository warehouseRepository;

    /**
     * 绑定仓库到店铺；已软停用的绑定会复活，编码不变。
     *
     * <p>涉及默认仓的变更通过 DB 命名锁串行化，保证同一店铺最多一个启用的默认仓。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public BindingInfo bind(long tenantId, long shopId, BindWarehouseRequest request) {
        requireShop(shopId);
        Warehouse warehouse = warehouseRepository.findById(tenantId, request.getWarehouseId())
                .orElseThrow(() -> new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_NOT_FOUND));
        WarehouseDomainService.assertBindable(warehouse, shopId);

        int priority = request.getPriority() == null ? DEFAULT_PRIORITY : request.getPriority();
        boolean wantDefault = Boolean.TRUE.equals(request.getIsDefault());
        boolean clearDefault = Boolean.FALSE.equals(request.getIsDefault());

        if (wantDefault) {
            bindingRepository.acquireDefaultLock(tenantId, shopId);
        }
        try {
            Optional<ShopWarehouseBinding> existing =
                    bindingRepository.findByShopAndWarehouse(tenantId, shopId, request.getWarehouseId());
            boolean insert = existing.isEmpty();
            ShopWarehouseBinding binding;
            if (insert) {
                binding = ShopWarehouseBinding.builder()
                        .tenantId(tenantId)
                        .shopId(shopId)
                        .warehouseId(request.getWarehouseId())
                        .defaultBinding(false)
                        .priority(priority)
                        .status(BindingStatus.ENABLED)
                        .build();
            } else {
                binding = existing.get();
                binding.activate();
                binding.changePriority(priority);
            }
            if (wantDefault) {
                bindingRepository.clearDefault(tenantId, shopId);
                binding.markDefault();
            } else if (clearDefault) {
                binding.clearDefault();
            }
            if (insert) {
                bindingRepository.insert(binding);
            } else {
                bindingRepository.update(binding);
            }
            return toInfo(binding);
        } finally {
            if (wantDefault) {
                bindingRepository.releaseDefaultLock(tenantId, shopId);
            }
        }
    }

    /**
     * 解绑：置为停用并取消默认标记。
     */
    @Transactional(rollbackFor = Exception.class)
    public void unbind(long tenantId, long shopId, long bindingId) {
        requireShop(shopId);
        bindingRepository.acquireDefaultLock(tenantId, shopId);
        try {
            ShopWarehouseBinding binding = bindingRepository.findById(tenantId, shopId, bindingId)
                    .orElseThrow(() -> new WarehouseBusinessException(BindingErrorCode.BINDING_NOT_FOUND));
            binding.deactivate();
            bindingRepository.update(binding);
        } finally {
            bindingRepository.releaseDefaultLock(tenantId, shopId);
        }
    }

    /**
     * 设置默认仓库；同一店铺只保留一个启用的默认仓。
     */
    @Transactional(rollbackFor = Exception.class)
    public BindingInfo setDefault(long tenantId, long shopId, long bindingId) {
        requireShop(shopId);
        bindingRepository.acquireDefaultLock(tenantId, shopId);
        try {
            ShopWarehouseBinding binding = bindingRepository.findById(tenantId, shopId, bindingId)
                    .orElseThrow(() -> new WarehouseBusinessException(BindingErrorCode.BINDING_NOT_FOUND));
            if (binding.getStatus() != BindingStatus.ENABLED) {
                throw new WarehouseBusinessException(BindingErrorCode.BINDING_STATUS_INVALID);
            }
            Warehouse warehouse = warehouseRepository.findById(tenantId, binding.getWarehouseId())
                    .orElseThrow(() -> new WarehouseBusinessException(WarehouseErrorCode.WAREHOUSE_NOT_FOUND));
            if (warehouse.getStatus() == WarehouseStatus.DISABLED) {
                throw new WarehouseBusinessException(BindingErrorCode.BINDING_WAREHOUSE_DISABLED);
            }
            bindingRepository.clearDefault(tenantId, shopId);
            binding.markDefault();
            bindingRepository.update(binding);
            return toInfo(binding);
        } finally {
            bindingRepository.releaseDefaultLock(tenantId, shopId);
        }
    }

    /**
     * 调整绑定优先级。
     */
    @Transactional(rollbackFor = Exception.class)
    public BindingInfo changePriority(long tenantId, long shopId, long bindingId,
                                      UpdateBindingPriorityRequest request) {
        requireShop(shopId);
        ShopWarehouseBinding binding = bindingRepository.findById(tenantId, shopId, bindingId)
                .orElseThrow(() -> new WarehouseBusinessException(BindingErrorCode.BINDING_NOT_FOUND));
        binding.changePriority(request.getPriority());
        bindingRepository.update(binding);
        return toInfo(binding);
    }

    /**
     * 店铺可用仓库列表（绑定启用 + 仓库启用）。
     */
    @Transactional(readOnly = true)
    public List<ShopWarehouseInfo> available(long tenantId, long shopId) {
        requireShop(shopId);
        return bindingRepository.findAvailable(tenantId, shopId).stream()
                .map(this::toInfo)
                .toList();
    }

    /**
     * 店铺默认仓库；未设置时返回 null。
     */
    @Transactional(readOnly = true)
    public ShopWarehouseInfo defaultWarehouse(long tenantId, long shopId) {
        requireShop(shopId);
        return bindingRepository.findDefault(tenantId, shopId).map(this::toInfo).orElse(null);
    }

    private void requireShop(long shopId) {
        if (shopId <= 0) {
            throw new WarehouseBusinessException(BindingErrorCode.BINDING_SHOP_REQUIRED);
        }
    }

    private BindingInfo toInfo(ShopWarehouseBinding binding) {
        return BindingInfo.builder()
                .bindingId(binding.getId())
                .tenantId(binding.getTenantId())
                .shopId(binding.getShopId())
                .warehouseId(binding.getWarehouseId())
                .isDefault(binding.isDefaultBinding())
                .priority(binding.getPriority())
                .status(binding.getStatus() == null ? null : binding.getStatus().code())
                .createdAt(binding.getCreatedAt())
                .updatedAt(binding.getUpdatedAt())
                .build();
    }

    private ShopWarehouseInfo toInfo(ShopWarehouseView view) {
        return ShopWarehouseInfo.builder()
                .bindingId(view.bindingId())
                .warehouseId(view.warehouseId())
                .warehouseCode(view.warehouseCode())
                .warehouseName(view.warehouseName())
                .warehouseType(view.warehouseType())
                .priority(view.priority())
                .isDefault(view.isDefault())
                .build();
    }
}
