package com.kemall.trade.order.infrastructure.persistence.repository;

import com.kemall.trade.order.domain.model.RefundOrder;
import com.kemall.trade.order.domain.model.RefundOrderItem;
import com.kemall.trade.order.domain.repository.RefundOrderRepository;
import com.kemall.trade.order.infrastructure.persistence.entity.RefundOrderItemPO;
import com.kemall.trade.order.infrastructure.persistence.entity.RefundOrderPO;
import com.kemall.trade.order.infrastructure.persistence.mapper.RefundOrderItemMapper;
import com.kemall.trade.order.infrastructure.persistence.mapper.RefundOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 退款单仓储实现（单据与明细同事务写入）。
 */
@Repository
@RequiredArgsConstructor
public class RefundOrderRepositoryImpl implements RefundOrderRepository {

    private final RefundOrderMapper refundOrderMapper;

    private final RefundOrderItemMapper refundOrderItemMapper;

    @Override
    public void save(RefundOrder refundOrder) {
        refundOrderMapper.insert(toPO(refundOrder));
        if (refundOrder.getItems() != null) {
            for (RefundOrderItem item : refundOrder.getItems()) {
                refundOrderItemMapper.insert(toItemPO(item));
            }
        }
    }

    @Override
    public void update(RefundOrder refundOrder) {
        RefundOrderPO po = toPO(refundOrder);
        po.setDeleted(null);
        refundOrderMapper.updateById(po);
    }

    @Override
    public Optional<RefundOrder> findByIdForUpdate(long refundOrderId) {
        return Optional.ofNullable(refundOrderMapper.selectByIdForUpdate(refundOrderId))
                .map(this::toDomainWithItems);
    }

    @Override
    public Optional<RefundOrder> findById(long refundOrderId) {
        return Optional.ofNullable(refundOrderMapper.selectById(refundOrderId))
                .map(this::toDomainWithItems);
    }

    @Override
    public Optional<RefundOrder> findByIdempotencyKey(long tenantId, String idempotencyKey) {
        return Optional.ofNullable(refundOrderMapper.selectByIdempotencyKey(tenantId, idempotencyKey))
                .map(this::toDomainWithItems);
    }

    private RefundOrder toDomainWithItems(RefundOrderPO po) {
        RefundOrder refundOrder = RefundOrder.restore(po.getId(), po.getTenantId(), po.getShopId(),
                po.getOrderId(), po.getOrderPaymentRecordId(), po.getRefundNo(), po.getPayRefundNo(),
                po.getUserId(), po.getRefundType(), po.getRefundAmount(), po.getCurrency(),
                po.getStatus(), po.getReasonType(), po.getReason(),
                po.getSkipInventoryCompensate() != null && po.getSkipInventoryCompensate() == 1,
                po.getOperationKey(),
                po.getRequestHash(), po.getIdempotencyKey(), po.getAppliedAt(), po.getCompletedAt());
        refundOrder.setCreatedAt(po.getCreatedAt());
        refundOrder.setUpdatedAt(po.getUpdatedAt());
        List<RefundOrderItemPO> items = refundOrderItemMapper.selectByRefundOrderId(po.getId());
        refundOrder.setItems(items.stream().map(this::toItemDomain).toList());
        return refundOrder;
    }

    private RefundOrderPO toPO(RefundOrder refundOrder) {
        RefundOrderPO po = new RefundOrderPO();
        po.setId(refundOrder.getId());
        po.setTenantId(refundOrder.getTenantId());
        po.setShopId(refundOrder.getShopId());
        po.setOrderId(refundOrder.getOrderId());
        po.setOrderPaymentRecordId(refundOrder.getOrderPaymentRecordId());
        po.setRefundNo(refundOrder.getRefundNo());
        po.setPayRefundNo(refundOrder.getPayRefundNo());
        po.setUserId(refundOrder.getUserId());
        po.setRefundType(refundOrder.getRefundType() == null ? null : refundOrder.getRefundType().code());
        po.setRefundAmount(refundOrder.getRefundAmount());
        po.setCurrency(refundOrder.getCurrency());
        po.setStatus(refundOrder.getStatus() == null ? null : refundOrder.getStatus().code());
        po.setReasonType(refundOrder.getReasonType());
        po.setReason(refundOrder.getReason());
        po.setSkipInventoryCompensate(refundOrder.isSkipInventoryCompensate() ? 1 : 0);
        po.setOperationKey(refundOrder.getOperationKey());
        po.setRequestHash(refundOrder.getRequestHash());
        po.setIdempotencyKey(refundOrder.getIdempotencyKey());
        po.setAppliedAt(refundOrder.getAppliedAt());
        po.setCompletedAt(refundOrder.getCompletedAt());
        return po;
    }

    private RefundOrderItemPO toItemPO(RefundOrderItem item) {
        RefundOrderItemPO po = new RefundOrderItemPO();
        po.setId(item.getId());
        po.setTenantId(item.getTenantId());
        po.setShopId(item.getShopId());
        po.setOrderId(item.getOrderId());
        po.setRefundOrderId(item.getRefundOrderId());
        po.setOrderItemId(item.getOrderItemId());
        po.setSkuId(item.getSkuId());
        po.setProductName(item.getProductName());
        po.setSkuName(item.getSkuName());
        po.setRefundQuantity(item.getRefundQuantity());
        po.setUnitPrice(item.getUnitPrice());
        po.setOriginalAmount(item.getOriginalAmount());
        po.setDiscountAmount(item.getDiscountAmount());
        po.setRefundAmount(item.getRefundAmount());
        return po;
    }

    private RefundOrderItem toItemDomain(RefundOrderItemPO po) {
        return RefundOrderItem.restore(po.getId(), po.getTenantId(), po.getShopId(), po.getOrderId(),
                po.getRefundOrderId(), po.getOrderItemId(), po.getSkuId(), po.getProductName(),
                po.getSkuName(), po.getRefundQuantity(), po.getUnitPrice(), po.getOriginalAmount(),
                po.getDiscountAmount(), po.getRefundAmount());
    }
}
