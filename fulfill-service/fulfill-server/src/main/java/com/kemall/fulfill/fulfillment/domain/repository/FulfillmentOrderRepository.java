package com.kemall.fulfill.fulfillment.domain.repository;

import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrder;

import java.util.List;
import java.util.Optional;

/**
 * 履约单聚合仓储端口。
 *
 * <p>聚合整体加载（主记录 + 明细 + 收货地址快照）；写入按主键升序，
 * 明细/地址快照创建后不再变更。</p>
 */
public interface FulfillmentOrderRepository {

    /**
     * 新聚合落库：主记录 + 明细（按 orderItemId 升序）+ 收货地址快照 + Outbox 事件（调用方同一事务内写入）。
     */
    void save(FulfillmentOrder order);

    /**
     * 更新履约进度：主记录（乐观锁 version）+ 明细已发/已取消数量（按主键升序）。
     */
    void updateProgress(FulfillmentOrder order);

    /**
     * 消费幂等预检：该租户订单是否已建履约单（uk_tenant_order 兜底）。
     */
    boolean existsByOrderId(long tenantId, long orderId);

    Optional<FulfillmentOrder> findByOrderId(long tenantId, long orderId);

    /**
     * 按交易订单号查询（一单一履约单，uk_tenant_order 保证唯一）。
     */
    Optional<FulfillmentOrder> findByOrderNo(long tenantId, String orderNo);

    /**
     * 消费者端按履约单号查询（仅 tenant 隔离，归属由调用方校验 userId）。
     */
    Optional<FulfillmentOrder> findByFulfillmentNo(long tenantId, String fulfillmentNo);

    /**
     * 店铺端按履约单号查询（tenant + shop 双隔离）。
     */
    Optional<FulfillmentOrder> findByFulfillmentNo(long tenantId, long shopId, String fulfillmentNo);

    /**
     * 店铺端按履约单号加行锁查询（发货、取消等状态迁移串行化）。
     */
    Optional<FulfillmentOrder> findByFulfillmentNoForUpdate(long tenantId, long shopId, String fulfillmentNo);

    /**
     * 按主键加行锁查询（物流回调按包裹上的履约单 ID 定位，保持「履约单 → 包裹」加锁顺序）。
     */
    Optional<FulfillmentOrder> findByIdForUpdate(long tenantId, long shopId, long id);

    /**
     * 店铺端分页（不传 status 表示全部状态；按 id 降序）。
     */
    PageSlice pageByShop(long tenantId, long shopId, Integer status, long page, long size);

    /**
     * 分页结果切片。
     */
    record PageSlice(List<FulfillmentOrder> orders, long total) {
    }
}
