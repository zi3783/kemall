package com.kemall.trade.order.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.model.CancelStatus;
import com.kemall.trade.order.domain.model.CancelTriggerSource;
import com.kemall.trade.order.domain.model.FulfillmentStatus;
import com.kemall.trade.order.domain.model.OrderAmount;
import com.kemall.trade.order.domain.model.OrderDiscount;
import com.kemall.trade.order.domain.model.OrderPaymentRecord;
import com.kemall.trade.order.domain.model.OrderReservationStatus;
import com.kemall.trade.order.domain.model.OrderStatus;
import com.kemall.trade.order.domain.model.PayStatus;
import com.kemall.trade.order.domain.model.PaymentRecordStatus;
import com.kemall.trade.order.domain.model.TimeoutMessageStatus;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.model.TradeOrderItem;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.order.infrastructure.persistence.entity.OrderDiscountPO;
import com.kemall.trade.order.infrastructure.persistence.entity.OrderPaymentRecordPO;
import com.kemall.trade.order.infrastructure.persistence.entity.TradeOrderItemPO;
import com.kemall.trade.order.infrastructure.persistence.entity.TradeOrderPO;
import com.kemall.trade.order.infrastructure.persistence.mapper.OrderDiscountMapper;
import com.kemall.trade.order.infrastructure.persistence.mapper.OrderPaymentRecordMapper;
import com.kemall.trade.order.infrastructure.persistence.mapper.TradeOrderItemMapper;
import com.kemall.trade.order.infrastructure.persistence.mapper.TradeOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 店铺子订单聚合仓储实现。
 *
 * <p>聚合装配：主记录 + 明细 + 优惠 + 支付记录，明细/优惠/支付记录按订单批量
 * 查询（IN 批查，避免 N+1）；写入前按 skuId / 主键稳定排序（防死锁约定）。</p>
 */
@Repository
@RequiredArgsConstructor
public class OrderRepositoryImpl implements OrderRepository {

    private final TradeOrderMapper orderMapper;

    private final TradeOrderItemMapper itemMapper;

    private final OrderDiscountMapper discountMapper;

    private final OrderPaymentRecordMapper paymentRecordMapper;

    @Override
    public void save(TradeOrder order) {
        orderMapper.insert(toPO(order));
        List<TradeOrderItem> items = order.getItems() == null ? List.of() : order.getItems();
        // 明细按 skuId 升序插入（多记录写库稳定排序约定）
        items.stream().sorted(Comparator.comparing(TradeOrderItem::getSkuId))
                .forEach(item -> itemMapper.insert(toPO(item)));
        List<OrderDiscount> discounts = order.getDiscounts() == null ? List.of() : order.getDiscounts();
        discounts.stream().sorted(Comparator.comparing(OrderDiscount::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(discount -> discountMapper.insert(toPO(discount)));
    }

    @Override
    public void savePaymentRecord(OrderPaymentRecord record) {
        paymentRecordMapper.insert(toPO(record));
    }

    /**
     * 只回写明细的售后占用列 after_sale_locked_qty（按明细 id 升序，聚合其余列不动）。
     */
    @Override
    public void updateItemsAfterSaleLocked(TradeOrder order) {
        if (order.getItems() == null) {
            return;
        }
        order.getItems().stream()
                .filter(item -> item.getId() != null)
                .sorted(Comparator.comparing(TradeOrderItem::getId))
                .forEach(item -> itemMapper.update(null,
                        Wrappers.<TradeOrderItemPO>lambdaUpdate()
                                .eq(TradeOrderItemPO::getId, item.getId())
                                .eq(TradeOrderItemPO::getTenantId, order.getTenantId())
                                .set(TradeOrderItemPO::getAfterSaleLockedQuantity,
                                        item.getAfterSaleLockedQuantity())));
    }

    @Override
    public void updateItemsRefundState(TradeOrder order) {
        if (order.getItems() == null) {
            return;
        }
        order.getItems().stream()
                .filter(item -> item.getId() != null)
                .sorted(Comparator.comparing(TradeOrderItem::getId))
                .forEach(item -> itemMapper.update(null,
                        Wrappers.<TradeOrderItemPO>lambdaUpdate()
                                .eq(TradeOrderItemPO::getId, item.getId())
                                .eq(TradeOrderItemPO::getTenantId, order.getTenantId())
                                .set(TradeOrderItemPO::getAfterSaleLockedQuantity,
                                        item.getAfterSaleLockedQuantity())
                                .set(TradeOrderItemPO::getRefundingQuantity,
                                        item.getRefundingQuantity())
                                .set(TradeOrderItemPO::getRefundingAmount,
                                        item.getRefundingAmount())
                                .set(TradeOrderItemPO::getRefundedQuantity,
                                        item.getRefundedQuantity())
                                .set(TradeOrderItemPO::getRefundedAmount,
                                        item.getRefundedAmount())));
    }

    @Override
    public void update(TradeOrder order) {
        int rows = orderMapper.updateById(toPO(order));
        if (rows == 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_CONCURRENT_MODIFIED,
                    Map.of("orderNo", String.valueOf(order.getOrderNo())));
        }
        // 明细只更新退款累计列（创建后其余列不可变），按主键升序防死锁
        if (order.getItems() != null) {
            order.getItems().stream()
                    .filter(item -> item.getId() != null)
                    .sorted(Comparator.comparing(TradeOrderItem::getId))
                    .forEach(item -> itemMapper.update(null,
                            Wrappers.<TradeOrderItemPO>lambdaUpdate()
                                    .eq(TradeOrderItemPO::getId, item.getId())
                                    .eq(TradeOrderItemPO::getTenantId, order.getTenantId())
                                    .set(TradeOrderItemPO::getRefundedQuantity, item.getRefundedQuantity())
                                    .set(TradeOrderItemPO::getRefundingQuantity, item.getRefundingQuantity())
                                    .set(TradeOrderItemPO::getRefundedAmount, item.getRefundedAmount())
                                    .set(TradeOrderItemPO::getRefundingAmount, item.getRefundingAmount())));
        }
        // 支付记录只更新支付/退款累计列，按主键升序
        if (order.getPaymentRecords() != null) {
            order.getPaymentRecords().stream()
                    .filter(record -> record.getId() != null)
                    .sorted(Comparator.comparing(OrderPaymentRecord::getId))
                    .forEach(record -> paymentRecordMapper.update(null,
                            Wrappers.<OrderPaymentRecordPO>lambdaUpdate()
                                    .eq(OrderPaymentRecordPO::getId, record.getId())
                                    .eq(OrderPaymentRecordPO::getTenantId, order.getTenantId())
                                    .set(OrderPaymentRecordPO::getPaymentStatus,
                                            record.getPaymentStatus() == null ? null : record.getPaymentStatus().code())
                                    .set(OrderPaymentRecordPO::getPaidAmount, record.getPaidAmount())
                                    .set(OrderPaymentRecordPO::getRefundedAmount, record.getRefundedAmount())
                                    .set(OrderPaymentRecordPO::getRefundingAmount, record.getRefundingAmount())
                                    .set(OrderPaymentRecordPO::getPaidAt, record.getPaidAt())));
        }
    }

    @Override
    public PageSlice page(QueryCriteria criteria, long page, long size) {
        var wrapper = Wrappers.<TradeOrderPO>lambdaQuery()
                .eq(TradeOrderPO::getTenantId, criteria.tenantId());
        if (criteria.userId() != null) {
            wrapper.eq(TradeOrderPO::getUserId, criteria.userId());
        }
        if (criteria.shopId() != null) {
            wrapper.eq(TradeOrderPO::getShopId, criteria.shopId());
        }
        if (criteria.statuses() != null && !criteria.statuses().isEmpty()) {
            wrapper.in(TradeOrderPO::getStatus, criteria.statuses());
        }
        if (criteria.fulfillmentStatus() != null) {
            wrapper.eq(TradeOrderPO::getFulfillmentStatus, criteria.fulfillmentStatus());
        }
        if (criteria.createdFrom() != null) {
            wrapper.ge(TradeOrderPO::getCreatedAt, criteria.createdFrom());
        }
        if (criteria.createdTo() != null) {
            wrapper.le(TradeOrderPO::getCreatedAt, criteria.createdTo());
        }
        wrapper.orderByDesc(TradeOrderPO::getId);
        Page<TradeOrderPO> mpPage = new Page<>(page, size);
        Page<TradeOrderPO> result = orderMapper.selectPage(mpPage, wrapper);
        return new PageSlice(assemble(criteria.tenantId(), result.getRecords()), result.getTotal());
    }

    @Override
    public Optional<TradeOrder> findByOrderNo(long tenantId, String orderNo) {
        return Optional.ofNullable(orderMapper.selectByOrderNo(tenantId, orderNo))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<TradeOrder> findById(long tenantId, long orderId) {
        TradeOrderPO po = orderMapper.selectById(orderId);
        if (po == null || po.getTenantId() == null || po.getTenantId() != tenantId) {
            return Optional.empty();
        }
        return Optional.of(assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<TradeOrder> findByOrderNoForUpdate(long tenantId, String orderNo) {
        return Optional.ofNullable(orderMapper.selectByOrderNoForUpdate(tenantId, orderNo))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<TradeOrder> findBySeckillRequestNo(long tenantId, String requestNo) {
        return Optional.ofNullable(orderMapper.selectBySeckillRequestNo(tenantId, requestNo))
                .map(this::toDomain);
    }

    @Override
    public List<TradeOrder> findByOrderNos(long tenantId, List<String> orderNos) {
        if (orderNos == null || orderNos.isEmpty()) {
            return List.of();
        }
        List<TradeOrderPO> pos = orderMapper.selectList(Wrappers.<TradeOrderPO>lambdaQuery()
                .eq(TradeOrderPO::getTenantId, tenantId)
                .in(TradeOrderPO::getOrderNo, orderNos)
                .orderByAsc(TradeOrderPO::getId));
        return assemble(tenantId, pos);
    }

    @Override
    public List<TradeOrder> findByGroupId(long tenantId, long orderGroupId) {
        return assemble(tenantId, orderMapper.selectByGroupId(tenantId, orderGroupId));
    }

    // ------------------------------------------------------------------
    // 聚合装配
    // ------------------------------------------------------------------

    private List<TradeOrder> assemble(long tenantId, List<TradeOrderPO> pos) {
        if (pos == null || pos.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = pos.stream().map(TradeOrderPO::getId).toList();
        Map<Long, List<TradeOrderItemPO>> itemsByOrder = groupByOrderId(
                itemMapper.selectByOrderIds(tenantId, orderIds), TradeOrderItemPO::getOrderId);
        Map<Long, List<OrderDiscountPO>> discountsByOrder = groupByOrderId(
                discountMapper.selectByOrderIds(tenantId, orderIds), OrderDiscountPO::getOrderId);
        Map<Long, List<OrderPaymentRecordPO>> paymentsByOrder = groupByOrderId(
                paymentRecordMapper.selectByOrderIds(tenantId, orderIds), OrderPaymentRecordPO::getOrderId);
        List<TradeOrder> orders = new ArrayList<>(pos.size());
        for (TradeOrderPO po : pos) {
            TradeOrder order = toDomain(po);
            order.setItems(itemsByOrder.getOrDefault(po.getId(), List.of())
                    .stream().map(this::toDomain).collect(Collectors.toCollection(ArrayList::new)));
            order.setDiscounts(discountsByOrder.getOrDefault(po.getId(), List.of())
                    .stream().map(this::toDomain).collect(Collectors.toCollection(ArrayList::new)));
            order.setPaymentRecords(paymentsByOrder.getOrDefault(po.getId(), List.of())
                    .stream().map(this::toDomain).collect(Collectors.toCollection(ArrayList::new)));
            orders.add(order);
        }
        return orders;
    }

    private <T> Map<Long, List<T>> groupByOrderId(Collection<T> rows, Function<T, Long> orderIdGetter) {
        return rows == null ? Map.of() : rows.stream().collect(Collectors.groupingBy(orderIdGetter));
    }

    // ------------------------------------------------------------------
    // PO ↔ Domain
    // ------------------------------------------------------------------

    private TradeOrderPO toPO(TradeOrder order) {
        TradeOrderPO po = new TradeOrderPO();
        po.setId(order.getId());
        po.setTenantId(order.getTenantId());
        po.setShopId(order.getShopId());
        po.setUserId(order.getUserId());
        po.setOrderGroupId(order.getOrderGroupId());
        po.setOrderNo(order.getOrderNo());
        po.setCurrency(order.getCurrency());
        po.setStatus(order.getStatus() == null ? null : order.getStatus().code());
        po.setPayStatus(order.getPayStatus() == null ? null : order.getPayStatus().code());
        po.setFulfillmentStatus(order.getFulfillmentStatus() == null ? null : order.getFulfillmentStatus().code());
        po.setCancelStatus(order.getCancelStatus() == null ? null : order.getCancelStatus().code());
        OrderAmount amount = order.getAmount() == null ? OrderAmount.zero() : order.getAmount();
        po.setTotalAmount(amount.totalAmount());
        po.setDiscountAmount(amount.discountAmount());
        po.setPayableAmount(amount.payableAmount());
        po.setPaidAmount(amount.paidAmount());
        po.setRefundedAmount(amount.refundedAmount());
        po.setRefundingAmount(amount.refundingAmount());
        po.setCancelReasonType(order.getCancelReasonType());
        po.setCancelReason(order.getCancelReason());
        po.setCancelRequestedByType(order.getCancelRequestedByType() == null
                ? null : order.getCancelRequestedByType().code());
        po.setCancelRequestedBy(order.getCancelRequestedBy());
        po.setCancelRequestedAt(order.getCancelRequestedAt());
        po.setCancelCompletedAt(order.getCancelCompletedAt());
        po.setPaymentDeadline(order.getPaymentDeadline());
        po.setTimeoutEventId(order.getTimeoutEventId());
        po.setTimeoutMessageStatus(order.getTimeoutMessageStatus() == null
                ? null : order.getTimeoutMessageStatus().code());
        po.setReservationId(order.getReservationId());
        po.setReservationStatus(order.getReservationStatus() == null
                ? null : order.getReservationStatus().code());
        po.setDeductedAt(order.getDeductedAt());
        po.setMarketingCalculationNo(order.getMarketingCalculationNo());
        po.setOrderSource(order.getOrderSource() == null ? TradeOrder.SOURCE_NORMAL : order.getOrderSource());
        po.setSeckillRequestNo(order.getSeckillRequestNo());
        po.setSeckillActivityId(order.getSeckillActivityId());
        po.setSeckillSkuId(order.getSeckillSkuId());
        po.setVersion(order.getVersion());
        return po;
    }

    private TradeOrder toDomain(TradeOrderPO po) {
        return TradeOrder.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .userId(po.getUserId())
                .orderGroupId(po.getOrderGroupId())
                .orderNo(po.getOrderNo())
                .currency(po.getCurrency())
                .status(OrderStatus.fromCode(po.getStatus()))
                .payStatus(PayStatus.fromCode(po.getPayStatus()))
                .fulfillmentStatus(FulfillmentStatus.fromCode(po.getFulfillmentStatus()))
                .cancelStatus(CancelStatus.fromCode(po.getCancelStatus()))
                .amount(OrderAmount.ofParts(po.getTotalAmount(), po.getDiscountAmount(),
                        po.getPayableAmount(), po.getPaidAmount(), po.getRefundedAmount(),
                        po.getRefundingAmount()))
                .cancelReasonType(po.getCancelReasonType())
                .cancelReason(po.getCancelReason())
                .cancelRequestedByType(po.getCancelRequestedByType() == null
                        ? null : CancelTriggerSource.fromCode(po.getCancelRequestedByType()))
                .cancelRequestedBy(po.getCancelRequestedBy())
                .cancelRequestedAt(po.getCancelRequestedAt())
                .cancelCompletedAt(po.getCancelCompletedAt())
                .paymentDeadline(po.getPaymentDeadline())
                .timeoutEventId(po.getTimeoutEventId())
                .timeoutMessageStatus(TimeoutMessageStatus.fromCode(po.getTimeoutMessageStatus()))
                .reservationId(po.getReservationId())
                .reservationStatus(OrderReservationStatus.fromCode(po.getReservationStatus()))
                .deductedAt(po.getDeductedAt())
                .marketingCalculationNo(po.getMarketingCalculationNo())
                .orderSource(po.getOrderSource())
                .seckillRequestNo(po.getSeckillRequestNo())
                .seckillActivityId(po.getSeckillActivityId())
                .seckillSkuId(po.getSeckillSkuId())
                .version(po.getVersion())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private TradeOrderItemPO toPO(TradeOrderItem item) {
        TradeOrderItemPO po = new TradeOrderItemPO();
        po.setId(item.getId());
        po.setTenantId(item.getTenantId());
        po.setShopId(item.getShopId());
        po.setOrderId(item.getOrderId());
        po.setSpuId(item.getSpuId());
        po.setSkuId(item.getSkuId());
        po.setProductName(item.getProductName());
        po.setSkuName(item.getSkuName());
        po.setSkuSpecJson(item.getSkuSpecJson());
        po.setMainImage(item.getMainImage());
        po.setQuantity(item.getQuantity());
        po.setRefundedQuantity(item.getRefundedQuantity());
        po.setRefundingQuantity(item.getRefundingQuantity());
        po.setAfterSaleLockedQuantity(item.getAfterSaleLockedQuantity());
        po.setUnitPrice(item.getUnitPrice());
        po.setOriginalAmount(item.getOriginalAmount());
        po.setDiscountAmount(item.getDiscountAmount());
        po.setPayableAmount(item.getPayableAmount());
        po.setRefundedAmount(item.getRefundedAmount());
        po.setRefundingAmount(item.getRefundingAmount());
        return po;
    }

    private TradeOrderItem toDomain(TradeOrderItemPO po) {
        TradeOrderItem item = TradeOrderItem.restore(po.getId(), po.getTenantId(), po.getShopId(), po.getOrderId(),
                po.getSpuId(), po.getSkuId(), po.getProductName(), po.getSkuName(),
                po.getSkuSpecJson(), po.getMainImage(), po.getQuantity(),
                po.getRefundedQuantity(), po.getRefundingQuantity(),
                po.getUnitPrice(), po.getOriginalAmount(), po.getDiscountAmount(),
                po.getPayableAmount(), po.getRefundedAmount(), po.getRefundingAmount());
        item.setAfterSaleLockedQuantity(po.getAfterSaleLockedQuantity() == null ? 0L
                : po.getAfterSaleLockedQuantity());
        return item;
    }

    private OrderDiscountPO toPO(OrderDiscount discount) {
        OrderDiscountPO po = new OrderDiscountPO();
        po.setId(discount.getId());
        po.setTenantId(discount.getTenantId());
        po.setShopId(discount.getShopId());
        po.setOrderId(discount.getOrderId());
        po.setOrderItemId(discount.getOrderItemId());
        po.setDiscountType(discount.getDiscountType());
        po.setPromotionId(discount.getPromotionId());
        po.setCouponId(discount.getCouponId());
        po.setDiscountName(discount.getDiscountName());
        po.setDiscountAmount(discount.getDiscountAmount());
        po.setAllocationJson(discount.getAllocationJson());
        return po;
    }

    private OrderDiscount toDomain(OrderDiscountPO po) {
        return OrderDiscount.create(po.getId(), po.getTenantId(), po.getShopId(), po.getOrderId(),
                po.getOrderItemId(), po.getDiscountType(), po.getPromotionId(), po.getCouponId(),
                po.getDiscountName(), po.getDiscountAmount(), po.getAllocationJson());
    }

    private OrderPaymentRecordPO toPO(OrderPaymentRecord record) {
        OrderPaymentRecordPO po = new OrderPaymentRecordPO();
        po.setId(record.getId());
        po.setTenantId(record.getTenantId());
        po.setShopId(record.getShopId());
        po.setOrderId(record.getOrderId());
        po.setPaymentNo(record.getPaymentNo());
        po.setPaymentAttemptNo(record.getPaymentAttemptNo());
        po.setPaymentAmount(record.getPaymentAmount());
        po.setPaidAmount(record.getPaidAmount());
        po.setRefundedAmount(record.getRefundedAmount());
        po.setRefundingAmount(record.getRefundingAmount());
        po.setPaymentStatus(record.getPaymentStatus() == null ? null : record.getPaymentStatus().code());
        po.setPaidAt(record.getPaidAt());
        return po;
    }

    private OrderPaymentRecord toDomain(OrderPaymentRecordPO po) {        return OrderPaymentRecord.restore(po.getId(), po.getTenantId(), po.getShopId(), po.getOrderId(),
                po.getPaymentNo(), po.getPaymentAttemptNo(), po.getPaymentAmount(), po.getPaidAmount(),
                po.getRefundedAmount(), po.getRefundingAmount(), po.getPaymentStatus(), po.getPaidAt());
    }
}
