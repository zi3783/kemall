package com.kemall.trade.order.infrastructure.persistence.repository;

import com.kemall.trade.order.domain.model.AfterSaleLock;
import com.kemall.trade.order.domain.repository.AfterSaleLockRepository;
import com.kemall.trade.order.infrastructure.persistence.entity.AfterSaleLockPO;
import com.kemall.trade.order.infrastructure.persistence.mapper.AfterSaleLockMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 售后数量预留记录仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class AfterSaleLockRepositoryImpl implements AfterSaleLockRepository {

    private final AfterSaleLockMapper lockMapper;

    @Override
    public void save(AfterSaleLock lock) {
        lockMapper.insert(toPO(lock));
    }

    @Override
    public List<AfterSaleLock> findByAftersaleNo(long tenantId, String aftersaleNo) {
        return lockMapper.selectByAftersaleNo(tenantId, aftersaleNo).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public void update(AfterSaleLock lock) {
        lockMapper.updateById(toPO(lock));
    }

    private AfterSaleLockPO toPO(AfterSaleLock lock) {
        AfterSaleLockPO po = new AfterSaleLockPO();
        po.setId(lock.getId());
        po.setTenantId(lock.getTenantId());
        po.setShopId(lock.getShopId());
        po.setOrderId(lock.getOrderId());
        po.setOrderNo(lock.getOrderNo());
        po.setOrderItemId(lock.getOrderItemId());
        po.setAftersaleNo(lock.getAftersaleNo());
        po.setLockedQty(lock.getLockedQty());
        po.setStatus(lock.getStatus());
        po.setRequestHash(lock.getRequestHash());
        po.setLockedAt(lock.getLockedAt());
        po.setReleasedAt(lock.getReleasedAt());
        return po;
    }

    private AfterSaleLock toDomain(AfterSaleLockPO po) {
        AfterSaleLock lock = AfterSaleLock.create(po.getId(), po.getTenantId(), po.getShopId(),
                po.getOrderId(), po.getOrderNo(), po.getOrderItemId(), po.getAftersaleNo(),
                po.getLockedQty() == null ? 0L : po.getLockedQty(), po.getRequestHash(), po.getLockedAt());
        if (po.getStatus() != null && po.getStatus() == AfterSaleLock.STATUS_RELEASED) {
            lock.markReleased(po.getReleasedAt());
        }
        lock.setCreatedAt(po.getCreatedAt());
        return lock;
    }
}
