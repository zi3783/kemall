package com.kemall.trade.ordergroup.domain.repository;

import com.kemall.trade.ordergroup.domain.model.TradeOrderGroup;

import java.util.List;
import java.util.Optional;

/**
 * 订单组聚合仓储端口。
 */
public interface OrderGroupRepository {

    void save(TradeOrderGroup group);

    /**
     * 更新（乐观锁 version；影响行数为 0 抛并发冲突）。
     */
    void update(TradeOrderGroup group);

    Optional<TradeOrderGroup> findByGroupNo(long tenantId, String groupNo);

    Optional<TradeOrderGroup> findByGroupNoForUpdate(long tenantId, String groupNo);

    /**
     * 按主键查询（租户校验在实现内断言）。
     */
    Optional<TradeOrderGroup> findById(long tenantId, long groupId);

    /**
     * 按主键加行锁查询（组聚合回写串行化）。
     */
    Optional<TradeOrderGroup> findByIdForUpdate(long tenantId, long groupId);

    /**
     * 分页结果切片。
     */
    record PageSlice(List<TradeOrderGroup> groups, long total) {
    }

    /**
     * 消费者端订单组分页（按 id 降序：最新在前）。
     */
    PageSlice pageByUser(long tenantId, long userId, long page, long size);
}
