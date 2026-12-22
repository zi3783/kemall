package com.kemall.trade.order.domain.repository;

import com.kemall.trade.order.domain.model.AfterSaleLock;

import java.util.List;

/**
 * 售后数量预留记录仓储端口。
 */
public interface AfterSaleLockRepository {

    /**
     * 落库（uk_tenant_aftersale_item 兜底并发）。
     */
    void save(AfterSaleLock lock);

    /**
     * 按售后单号查询全部预留记录（按 orderItemId 升序）。
     */
    List<AfterSaleLock> findByAftersaleNo(long tenantId, String aftersaleNo);

    /**
     * 更新（释放状态回写）。
     */
    void update(AfterSaleLock lock);
}
