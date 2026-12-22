package com.kemall.aftersale.aftersale.domain.repository;

import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;

import java.util.Optional;

/**
 * 售后单聚合仓储端口。
 *
 * <p>加锁顺序约定：主单行锁 → 明细行锁 → 包裹/验收行锁。
 * {@link #findByIdForUpdate} 同时锁定主单与全部明细行（明细按 id 升序）。</p>
 */
public interface AftersaleOrderRepository {

    /**
     * 新建售后单（主单 + 明细一起插入，明细按 id 升序写入防死锁）。
     */
    void save(AftersaleOrder order);

    /**
     * 乐观锁更新主单与明细（明细按 id 升序更新）；version 不匹配抛并发异常。
     */
    void update(AftersaleOrder order);

    /**
     * 按主键查询（含明细）。
     */
    Optional<AftersaleOrder> findById(long tenantId, long shopId, long id);

    /**
     * 按主键行锁查询（主单 FOR UPDATE + 明细 FOR UPDATE，均按 id 升序）。
     */
    Optional<AftersaleOrder> findByIdForUpdate(long tenantId, long shopId, long id);

    /**
     * 按售后单号查询（幂等键定位，含明细）。
     */
    Optional<AftersaleOrder> findByAftersaleNo(long tenantId, String aftersaleNo);

    /**
     * 按订单号查询该订单全部售后单（含明细）。
     */
    java.util.List<AftersaleOrder> findByOrderNo(long tenantId, String orderNo);

    /**
     * 分页查询（createdAt 降序，含明细）。
     *
     * @param shopId  可空：consumer 维度不限定店铺
     * @param userId  可空：shop 维度不限定用户
     * @param status  可空：状态筛选
     * @param type    可空：类型筛选
     * @param offset  起始偏移（(page-1)*size）
     * @param limit   页大小（≤ 100）
     */
    java.util.List<AftersaleOrder> page(long tenantId, Long shopId, Long userId, Integer status,
                                        Integer type, long offset, int limit);

    /**
     * 分页计数（与 {@link #page} 同筛选条件）。
     */
    long count(long tenantId, Long shopId, Long userId, Integer status, Integer type);
}
