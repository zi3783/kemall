package com.kemall.inventory.stock.operation.domain.repository;

import com.kemall.inventory.stock.operation.domain.model.StockOperation;

import java.util.Optional;

/**
 * 库存操作仓储端口。
 *
 * <p>仅提供幂等键查询、操作编号查询与成功操作落库；不提供修改 / 删除。</p>
 */
public interface OperationRepository {

    /**
     * 按幂等键查询操作记录（同租户 + 店铺 + 幂等键唯一）。
     */
    Optional<StockOperation> findByIdempotencyKey(long tenantId, long shopId, String idempotencyKey);

    /**
     * 按操作编号查询。
     */
    Optional<StockOperation> findByOperationNo(long tenantId, String operationNo);

    /**
     * 落库一条成功操作记录。
     */
    StockOperation save(StockOperation operation);

    /**
     * 获取同幂等键的跨实例串行化锁（Redisson 分布式锁）。
     *
     * @throws com.kemall.inventory.stock.operation.domain.exception.OperationBusinessException 锁超时
     */
    void acquireIdempotencyLock(long tenantId, long shopId, String idempotencyKey, int timeoutSeconds);

    /**
     * 释放同幂等键的串行化锁（仅当前线程持有时释放）。
     */
    void releaseIdempotencyLock(long tenantId, long shopId, String idempotencyKey);
}
