package com.kemall.trade.order.domain.repository;

import com.kemall.trade.order.domain.model.OrderPaymentRecord;
import com.kemall.trade.order.domain.model.TradeOrder;

import java.util.List;
import java.util.Optional;

/**
 * 店铺子订单聚合仓储端口。
 *
 * <p>聚合整体加载（主记录 + 明细 + 优惠 + 支付记录）；
 * 更新只覆盖主记录（明细/优惠创建后不可变，退款走专门流程）。</p>
 */
public interface OrderRepository {

    /**
     * 新聚合落库：主记录 + 明细 + 优惠（明细按 skuId 升序插入，防死锁约定）。
     */
    void save(TradeOrder order);

    /**
     * 更新主记录（乐观锁 version；影响行数为 0 抛并发冲突）。
     */
    void update(TradeOrder order);

    /**
     * 只回写明细的售后占用列 after_sale_locked_qty（按明细 id 升序，聚合其余列不动）。
     */
    void updateItemsAfterSaleLocked(TradeOrder order);

    /**
     * 只回写明细的退款状态列（售后占用 / 退款处理中 / 已退款的数量与金额），
     * 用于退款发起时「售后占用 → 退款处理中」的接替写入（聚合与其余列不动）。
     */
    void updateItemsRefundState(TradeOrder order);

    /**
     * 新增支付关联记录（下单 Confirm 写占位记录用；聚合 update 只更新已存在记录的累计列）。
     */
    void savePaymentRecord(OrderPaymentRecord record);

    Optional<TradeOrder> findByOrderNo(long tenantId, String orderNo);

    /**
     * 按主键查询（含租户校验，非锁定读）：退款结果事件消费时由 refund_order.order_id 反查订单。
     */
    Optional<TradeOrder> findById(long tenantId, long orderId);

    /**
     * 按订单号加行锁查询（取消/关闭等状态迁移串行化）。
     */
    Optional<TradeOrder> findByOrderNoForUpdate(long tenantId, String orderNo);

    /**
     * 批量按订单号查询（按 orderNo 升序返回，调用方保证 tenantId 一致）。
     */
    List<TradeOrder> findByOrderNos(long tenantId, List<String> orderNos);

    /**
     * 按秒杀请求号查询订单（秒杀消息重投时的幂等判据，依赖 uk_seckill_request）。
     */
    Optional<TradeOrder> findBySeckillRequestNo(long tenantId, String requestNo);

    /**
     * 订单组全部子订单（按 id 升序，组取消稳定顺序）。
     */
    List<TradeOrder> findByGroupId(long tenantId, long orderGroupId);

    /**
     * 分页查询条件（消费者端按 userId、店铺端按 shopId 过滤；其余为可选筛选）。
     */
    record QueryCriteria(Long tenantId, Long userId, Long shopId,
                         List<Integer> statuses, Integer fulfillmentStatus,
                         java.time.LocalDateTime createdFrom, java.time.LocalDateTime createdTo) {
    }

    /**
     * 分页结果切片。
     */
    record PageSlice(List<TradeOrder> orders, long total) {
    }

    /**
     * 分页查询（按 id 降序：最新订单在前）。
     */
    PageSlice page(QueryCriteria criteria, long page, long size);
}
