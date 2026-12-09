package com.kemall.inventory.warehouse.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.inventory.warehouse.domain.exception.BindingErrorCode;
import com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException;
import com.kemall.inventory.warehouse.domain.model.BindingStatus;
import com.kemall.inventory.warehouse.domain.model.ShopWarehouseBinding;
import com.kemall.inventory.warehouse.domain.model.ShopWarehouseView;
import com.kemall.inventory.warehouse.domain.repository.ShopWarehouseBindingRepository;
import com.kemall.inventory.warehouse.infrastructure.persistence.entity.ShopWarehouseBindingPO;
import com.kemall.inventory.warehouse.infrastructure.persistence.entity.ShopWarehouseViewPO;
import com.kemall.inventory.warehouse.infrastructure.persistence.mapper.ShopWarehouseBindingMapper;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * 店铺仓库绑定仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class ShopWarehouseBindingRepositoryImpl implements ShopWarehouseBindingRepository {

    /** 默认仓库串行锁等待上限（秒） */
    private static final long DEFAULT_LOCK_WAIT_SECONDS = 3;

    /** 默认仓库锁租期（秒）：覆盖 bind/unbind/setDefault 事务执行时长 */
    private static final long DEFAULT_LOCK_LEASE_SECONDS = 30;

    private static final String DEFAULT_LOCK_KEY_PREFIX = "inv:binding:default:";

    private final ShopWarehouseBindingMapper bindingMapper;

    private final RedissonClient redissonClient;

    @Override
    public Optional<ShopWarehouseBinding> findById(long tenantId, long shopId, long bindingId) {
        ShopWarehouseBindingPO po = bindingMapper.selectOne(Wrappers.<ShopWarehouseBindingPO>lambdaQuery()
                .eq(ShopWarehouseBindingPO::getTenantId, tenantId)
                .eq(ShopWarehouseBindingPO::getShopId, shopId)
                .eq(ShopWarehouseBindingPO::getId, bindingId));
        return Optional.ofNullable(po).map(this::toDomain);
    }

    @Override
    public Optional<ShopWarehouseBinding> findByShopAndWarehouse(long tenantId, long shopId, long warehouseId) {
        ShopWarehouseBindingPO po = bindingMapper.selectOne(Wrappers.<ShopWarehouseBindingPO>lambdaQuery()
                .eq(ShopWarehouseBindingPO::getTenantId, tenantId)
                .eq(ShopWarehouseBindingPO::getShopId, shopId)
                .eq(ShopWarehouseBindingPO::getWarehouseId, warehouseId));
        return Optional.ofNullable(po).map(this::toDomain);
    }

    @Override
    public void insert(ShopWarehouseBinding binding) {
        ShopWarehouseBindingPO po = toPO(binding);
        try {
            bindingMapper.insert(po);
        } catch (DuplicateKeyException e) {
            throw new WarehouseBusinessException(BindingErrorCode.BINDING_CONFLICT);
        }
        binding.setId(po.getId());
        binding.setCreatedAt(po.getCreatedAt());
        binding.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public void update(ShopWarehouseBinding binding) {
        LocalDateTime now = LocalDateTime.now();
        int rows = bindingMapper.update(null, Wrappers.<ShopWarehouseBindingPO>lambdaUpdate()
                .eq(ShopWarehouseBindingPO::getId, binding.getId())
                .eq(ShopWarehouseBindingPO::getTenantId, binding.getTenantId())
                .eq(ShopWarehouseBindingPO::getShopId, binding.getShopId())
                .set(ShopWarehouseBindingPO::getIsDefault, binding.isDefaultBinding() ? 1 : 0)
                .set(ShopWarehouseBindingPO::getPriority, binding.getPriority())
                .set(ShopWarehouseBindingPO::getStatus, binding.getStatus().code())
                .set(ShopWarehouseBindingPO::getUpdatedAt, now));
        if (rows == 0) {
            throw new WarehouseBusinessException(BindingErrorCode.BINDING_NOT_FOUND);
        }
        binding.setUpdatedAt(now);
    }

    @Override
    public void clearDefault(long tenantId, long shopId) {
        bindingMapper.update(null, Wrappers.<ShopWarehouseBindingPO>lambdaUpdate()
                .eq(ShopWarehouseBindingPO::getTenantId, tenantId)
                .eq(ShopWarehouseBindingPO::getShopId, shopId)
                .eq(ShopWarehouseBindingPO::getIsDefault, 1)
                .set(ShopWarehouseBindingPO::getIsDefault, 0)
                .set(ShopWarehouseBindingPO::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public List<ShopWarehouseView> findAvailable(long tenantId, long shopId) {
        return bindingMapper.selectAvailable(tenantId, shopId).stream().map(this::toView).toList();
    }

    @Override
    public Optional<ShopWarehouseView> findDefault(long tenantId, long shopId) {
        return Optional.ofNullable(bindingMapper.selectDefault(tenantId, shopId)).map(this::toView);
    }

    @Override
    public void acquireDefaultLock(long tenantId, long shopId) {
        RLock lock = redissonClient.getLock(lockKey(tenantId, shopId));
        boolean acquired;
        try {
            acquired = lock.tryLock(DEFAULT_LOCK_WAIT_SECONDS, DEFAULT_LOCK_LEASE_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WarehouseBusinessException(BindingErrorCode.BINDING_LOCK_TIMEOUT);
        }
        if (!acquired) {
            throw new WarehouseBusinessException(BindingErrorCode.BINDING_LOCK_TIMEOUT);
        }
    }

    @Override
    public void releaseDefaultLock(long tenantId, long shopId) {
        RLock lock = redissonClient.getLock(lockKey(tenantId, shopId));
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }

    private String lockKey(long tenantId, long shopId) {
        return DEFAULT_LOCK_KEY_PREFIX + tenantId + ":" + shopId;
    }

    private ShopWarehouseBinding toDomain(ShopWarehouseBindingPO po) {
        return ShopWarehouseBinding.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .warehouseId(po.getWarehouseId())
                .defaultBinding(po.getIsDefault() != null && po.getIsDefault() == 1)
                .priority(po.getPriority())
                .status(BindingStatus.of(po.getStatus()))
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private ShopWarehouseBindingPO toPO(ShopWarehouseBinding binding) {
        ShopWarehouseBindingPO po = new ShopWarehouseBindingPO();
        po.setId(binding.getId());
        po.setTenantId(binding.getTenantId());
        po.setShopId(binding.getShopId());
        po.setWarehouseId(binding.getWarehouseId());
        po.setIsDefault(binding.isDefaultBinding() ? 1 : 0);
        po.setPriority(binding.getPriority());
        po.setStatus(binding.getStatus().code());
        return po;
    }

    private ShopWarehouseView toView(ShopWarehouseViewPO po) {
        return new ShopWarehouseView(
                po.getBindingId(),
                po.getWarehouseId(),
                po.getWarehouseCode(),
                po.getWarehouseName(),
                po.getWarehouseType(),
                po.getPriority(),
                po.getIsDefault() != null && po.getIsDefault() == 1);
    }
}
