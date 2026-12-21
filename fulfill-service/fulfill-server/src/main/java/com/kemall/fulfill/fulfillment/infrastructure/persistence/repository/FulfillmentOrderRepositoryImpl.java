package com.kemall.fulfill.fulfillment.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrder;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrderItem;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentReceiver;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentStatus;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.fulfillment.domain.repository.FulfillmentOrderRepository;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.FulfillmentOrderItemPO;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.FulfillmentOrderPO;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.FulfillmentOrderReceiverPO;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper.FulfillmentOrderItemMapper;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper.FulfillmentOrderMapper;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper.FulfillmentOrderReceiverMapper;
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
 * 履约单聚合仓储实现。
 *
 * <p>聚合装配：主记录 + 商品明细 + 收货地址快照，明细/地址按履约单批量查询（IN 批查，避免 N+1）；
 * 明细插入按 orderItemId 升序（多记录写库稳定排序，防死锁约定）。</p>
 */
@Repository
@RequiredArgsConstructor
public class FulfillmentOrderRepositoryImpl implements FulfillmentOrderRepository {

    private final FulfillmentOrderMapper orderMapper;

    private final FulfillmentOrderItemMapper itemMapper;

    private final FulfillmentOrderReceiverMapper receiverMapper;

    @Override
    public void save(FulfillmentOrder order) {
        orderMapper.insert(toPO(order));
        List<FulfillmentOrderItem> items = order.getItems() == null ? List.of() : order.getItems();
        items.stream()
                .sorted(Comparator.comparing(FulfillmentOrderItem::getOrderItemId))
                .forEach(item -> itemMapper.insert(toPO(item)));
        if (order.getReceiver() != null) {
            receiverMapper.insert(toPO(order.getReceiver()));
        }
    }

    @Override
    public void updateProgress(FulfillmentOrder order) {
        int rows = orderMapper.updateById(toPO(order));
        if (rows == 0) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_CONCURRENT_MODIFIED,
                    Map.of("fulfillmentNo", String.valueOf(order.getFulfillmentNo())));
        }
        if (order.getItems() == null) {
            return;
        }
        // 明细只更新履约进度列（创建后快照列不可变），按主键升序防死锁
        order.getItems().stream()
                .filter(item -> item.getId() != null)
                .sorted(Comparator.comparing(FulfillmentOrderItem::getId))
                .forEach(item -> itemMapper.update(null,
                        Wrappers.<FulfillmentOrderItemPO>lambdaUpdate()
                                .eq(FulfillmentOrderItemPO::getId, item.getId())
                                .eq(FulfillmentOrderItemPO::getTenantId, order.getTenantId())
                                .set(FulfillmentOrderItemPO::getShippedQuantity, item.getShippedQuantity())
                                .set(FulfillmentOrderItemPO::getReceivedQuantity, item.getReceivedQuantity())
                                .set(FulfillmentOrderItemPO::getCancelledQuantity, item.getCancelledQuantity())));
    }

    @Override
    public boolean existsByOrderId(long tenantId, long orderId) {
        Long count = orderMapper.selectCount(Wrappers.<FulfillmentOrderPO>lambdaQuery()
                .eq(FulfillmentOrderPO::getTenantId, tenantId)
                .eq(FulfillmentOrderPO::getOrderId, orderId));
        return count != null && count > 0;
    }

    @Override
    public Optional<FulfillmentOrder> findByOrderId(long tenantId, long orderId) {
        return Optional.ofNullable(orderMapper.selectByOrderId(tenantId, orderId))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<FulfillmentOrder> findByOrderNo(long tenantId, String orderNo) {
        return Optional.ofNullable(orderMapper.selectByOrderNo(tenantId, orderNo))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<FulfillmentOrder> findByFulfillmentNo(long tenantId, String fulfillmentNo) {
        return Optional.ofNullable(orderMapper.selectByTenantFulfillmentNo(tenantId, fulfillmentNo))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<FulfillmentOrder> findByFulfillmentNo(long tenantId, long shopId, String fulfillmentNo) {
        return Optional.ofNullable(orderMapper.selectByFulfillmentNo(tenantId, shopId, fulfillmentNo))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<FulfillmentOrder> findByFulfillmentNoForUpdate(long tenantId, long shopId,
                                                                   String fulfillmentNo) {
        return Optional.ofNullable(orderMapper.selectByFulfillmentNoForUpdate(tenantId, shopId, fulfillmentNo))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<FulfillmentOrder> findByIdForUpdate(long tenantId, long shopId, long id) {
        return Optional.ofNullable(orderMapper.selectByIdForUpdate(tenantId, shopId, id))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public PageSlice pageByShop(long tenantId, long shopId, Integer status, long page, long size) {
        var wrapper = Wrappers.<FulfillmentOrderPO>lambdaQuery()
                .eq(FulfillmentOrderPO::getTenantId, tenantId)
                .eq(FulfillmentOrderPO::getShopId, shopId);
        if (status != null) {
            wrapper.eq(FulfillmentOrderPO::getStatus, status);
        }
        wrapper.orderByDesc(FulfillmentOrderPO::getId);
        Page<FulfillmentOrderPO> result = orderMapper.selectPage(new Page<>(page, size), wrapper);
        return new PageSlice(assemble(tenantId, result.getRecords()), result.getTotal());
    }

    // ------------------------------------------------------------------
    // 聚合装配
    // ------------------------------------------------------------------

    private List<FulfillmentOrder> assemble(long tenantId, List<FulfillmentOrderPO> pos) {
        if (pos == null || pos.isEmpty()) {
            return List.of();
        }
        List<Long> ids = pos.stream().map(FulfillmentOrderPO::getId).toList();
        Map<Long, List<FulfillmentOrderItemPO>> itemsById = groupByOrderId(
                itemMapper.selectByFulfillmentOrderIds(tenantId, ids), FulfillmentOrderItemPO::getFulfillmentOrderId);
        Map<Long, List<FulfillmentOrderReceiverPO>> receiversById = groupByOrderId(
                receiverMapper.selectByFulfillmentOrderIds(tenantId, ids),
                FulfillmentOrderReceiverPO::getFulfillmentOrderId);
        List<FulfillmentOrder> orders = new ArrayList<>(pos.size());
        for (FulfillmentOrderPO po : pos) {
            FulfillmentOrder order = toDomain(po);
            order.setItems(itemsById.getOrDefault(po.getId(), List.of())
                    .stream().map(this::toDomain).collect(Collectors.toCollection(ArrayList::new)));
            List<FulfillmentOrderReceiverPO> receivers = receiversById.getOrDefault(po.getId(), List.of());
            order.setReceiver(receivers.isEmpty() ? null : toDomain(receivers.get(0)));
            orders.add(order);
        }
        return orders;
    }

    private <T> Map<Long, List<T>> groupByOrderId(Collection<T> rows, Function<T, Long> keyGetter) {
        return rows == null ? Map.of() : rows.stream().collect(Collectors.groupingBy(keyGetter));
    }

    // ------------------------------------------------------------------
    // PO ↔ Domain
    // ------------------------------------------------------------------

    private FulfillmentOrderPO toPO(FulfillmentOrder order) {
        FulfillmentOrderPO po = new FulfillmentOrderPO();
        po.setId(order.getId());
        po.setTenantId(order.getTenantId());
        po.setShopId(order.getShopId());
        po.setFulfillmentNo(order.getFulfillmentNo());
        po.setOrderId(order.getOrderId());
        po.setOrderNo(order.getOrderNo());
        po.setUserId(order.getUserId());
        po.setStatus(order.getStatus() == null ? null : order.getStatus().code());
        po.setTotalQuantity(order.getTotalQuantity());
        po.setShippedQuantity(order.getShippedQuantity());
        po.setReceivedQuantity(order.getReceivedQuantity());
        po.setCancelledQuantity(order.getCancelledQuantity());
        po.setStartedAt(order.getStartedAt());
        po.setAllShippedAt(order.getAllShippedAt());
        po.setCompletedAt(order.getCompletedAt());
        po.setCanceledAt(order.getCanceledAt());
        po.setCancelReasonType(order.getCancelReasonType());
        po.setCancelReason(order.getCancelReason());
        po.setCancelledByType(order.getCancelledByType());
        po.setCancelledBy(order.getCancelledBy());
        po.setVersion(order.getVersion());
        po.setRemark(order.getRemark());
        return po;
    }

    private FulfillmentOrder toDomain(FulfillmentOrderPO po) {
        return FulfillmentOrder.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .fulfillmentNo(po.getFulfillmentNo())
                .orderId(po.getOrderId())
                .orderNo(po.getOrderNo())
                .userId(po.getUserId())
                .status(FulfillmentStatus.fromCode(po.getStatus()))
                .totalQuantity(po.getTotalQuantity())
                .shippedQuantity(po.getShippedQuantity())
                .receivedQuantity(po.getReceivedQuantity())
                .cancelledQuantity(po.getCancelledQuantity())
                .startedAt(po.getStartedAt())
                .allShippedAt(po.getAllShippedAt())
                .completedAt(po.getCompletedAt())
                .canceledAt(po.getCanceledAt())
                .cancelReasonType(po.getCancelReasonType())
                .cancelReason(po.getCancelReason())
                .cancelledByType(po.getCancelledByType())
                .cancelledBy(po.getCancelledBy())
                .version(po.getVersion())
                .remark(po.getRemark())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private FulfillmentOrderItemPO toPO(FulfillmentOrderItem item) {
        FulfillmentOrderItemPO po = new FulfillmentOrderItemPO();
        po.setId(item.getId());
        po.setTenantId(item.getTenantId());
        po.setShopId(item.getShopId());
        po.setFulfillmentOrderId(item.getFulfillmentOrderId());
        po.setOrderId(item.getOrderId());
        po.setOrderItemId(item.getOrderItemId());
        po.setSkuId(item.getSkuId());
        po.setSpuName(item.getSpuName());
        po.setSkuName(item.getSkuName());
        po.setSkuSpecJson(item.getSkuSpecJson());
        po.setRequiredQuantity(item.getRequiredQuantity());
        po.setShippedQuantity(item.getShippedQuantity());
        po.setReceivedQuantity(item.getReceivedQuantity());
        po.setCancelledQuantity(item.getCancelledQuantity());
        return po;
    }

    private FulfillmentOrderItem toDomain(FulfillmentOrderItemPO po) {
        return FulfillmentOrderItem.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .fulfillmentOrderId(po.getFulfillmentOrderId())
                .orderId(po.getOrderId())
                .orderItemId(po.getOrderItemId())
                .skuId(po.getSkuId())
                .spuName(po.getSpuName())
                .skuName(po.getSkuName())
                .skuSpecJson(po.getSkuSpecJson())
                .requiredQuantity(po.getRequiredQuantity())
                .shippedQuantity(po.getShippedQuantity())
                .receivedQuantity(po.getReceivedQuantity())
                .cancelledQuantity(po.getCancelledQuantity())
                .build();
    }

    private FulfillmentOrderReceiverPO toPO(FulfillmentReceiver receiver) {
        FulfillmentOrderReceiverPO po = new FulfillmentOrderReceiverPO();
        po.setId(receiver.id());
        po.setTenantId(receiver.tenantId());
        po.setShopId(receiver.shopId());
        po.setFulfillmentOrderId(receiver.fulfillmentOrderId());
        po.setOrderId(receiver.orderId());
        po.setReceiverName(receiver.receiverName());
        po.setReceiverPhone(receiver.receiverPhone());
        po.setCountry(receiver.country());
        po.setState(receiver.state());
        po.setCity(receiver.city());
        po.setDistrict(receiver.district());
        po.setAddress(receiver.address());
        po.setPostalCode(receiver.postalCode());
        return po;
    }

    private FulfillmentReceiver toDomain(FulfillmentOrderReceiverPO po) {
        return new FulfillmentReceiver(po.getId(), po.getTenantId(), po.getShopId(), po.getFulfillmentOrderId(),
                po.getOrderId(), po.getReceiverName(), po.getReceiverPhone(), po.getCountry(), po.getState(),
                po.getCity(), po.getDistrict(), po.getAddress(), po.getPostalCode());
    }
}
