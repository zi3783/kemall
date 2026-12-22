package com.kemall.aftersale.aftersale.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.model.AftersaleItem;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleStatus;
import com.kemall.aftersale.aftersale.domain.model.AftersaleType;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.aftersale.infrastructure.persistence.entity.AftersaleItemPO;
import com.kemall.aftersale.aftersale.infrastructure.persistence.entity.AftersaleOrderPO;
import com.kemall.aftersale.aftersale.infrastructure.persistence.mapper.AftersaleItemMapper;
import com.kemall.aftersale.aftersale.infrastructure.persistence.mapper.AftersaleOrderMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 售后单聚合仓储实现。
 *
 * <p>写路径：明细按 id 升序落库/更新（防死锁约定）；主单乐观锁更新，
 * version 不匹配抛 {@link AftersaleErrorCode#AFTERSALE_CONCURRENT_MODIFIED}。</p>
 */
@Repository
@RequiredArgsConstructor
public class AftersaleOrderRepositoryImpl implements AftersaleOrderRepository {

    private final AftersaleOrderMapper orderMapper;

    private final AftersaleItemMapper itemMapper;

    @Override
    public void save(AftersaleOrder order) {
        try {
            orderMapper.insert(toOrderPO(order));
        } catch (DuplicateKeyException e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_CONCURRENT_MODIFIED,
                    java.util.Map.of("aftersaleNo", order.getAftersaleNo()));
        }
        List<AftersaleItem> items = order.sortedItems();
        for (AftersaleItem item : items) {
            itemMapper.insert(toItemPO(item));
        }
    }

    @Override
    public void update(AftersaleOrder order) {
        AftersaleOrderPO po = toOrderPO(order);
        int rows = orderMapper.updateWithVersion(po);
        if (rows == 0) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_CONCURRENT_MODIFIED,
                    java.util.Map.of("aftersaleNo", order.getAftersaleNo()));
        }
        order.setVersion(order.getVersion() + 1);
        for (AftersaleItem item : order.sortedItems()) {
            itemMapper.updateById(toItemPO(item));
        }
    }

    @Override
    public Optional<AftersaleOrder> findById(long tenantId, long shopId, long id) {
        AftersaleOrderPO po = orderMapper.selectOne(new LambdaQueryWrapper<AftersaleOrderPO>()
                .eq(AftersaleOrderPO::getTenantId, tenantId)
                .eq(AftersaleOrderPO::getShopId, shopId)
                .eq(AftersaleOrderPO::getId, id));
        return Optional.ofNullable(po).map(this::loadWithItems);
    }

    @Override
    public Optional<AftersaleOrder> findByIdForUpdate(long tenantId, long shopId, long id) {
        AftersaleOrderPO po = orderMapper.findByIdForUpdate(tenantId, shopId, id);
        if (po == null) {
            return Optional.empty();
        }
        List<AftersaleItemPO> itemPOs = itemMapper.lockByAftersaleId(tenantId, shopId, id);
        return Optional.of(toDomain(po, itemPOs));
    }

    @Override
    public Optional<AftersaleOrder> findByAftersaleNo(long tenantId, String aftersaleNo) {
        AftersaleOrderPO po = orderMapper.selectOne(new LambdaQueryWrapper<AftersaleOrderPO>()
                .eq(AftersaleOrderPO::getTenantId, tenantId)
                .eq(AftersaleOrderPO::getAftersaleNo, aftersaleNo));
        return Optional.ofNullable(po).map(this::loadWithItems);
    }

    @Override
    public List<AftersaleOrder> findByOrderNo(long tenantId, String orderNo) {
        List<AftersaleOrderPO> pos = orderMapper.selectList(new LambdaQueryWrapper<AftersaleOrderPO>()
                .eq(AftersaleOrderPO::getTenantId, tenantId)
                .eq(AftersaleOrderPO::getOrderNo, orderNo)
                .orderByDesc(AftersaleOrderPO::getCreatedAt));
        return pos.stream().map(this::loadWithItems).toList();
    }

    @Override
    public List<AftersaleOrder> page(long tenantId, Long shopId, Long userId, Integer status,
                                     Integer type, long offset, int limit) {
        return orderMapper.selectList(queryOf(tenantId, shopId, userId, status, type)
                        .orderByDesc(AftersaleOrderPO::getCreatedAt)
                        .last("LIMIT " + limit + " OFFSET " + offset))
                .stream().map(this::loadWithItems).toList();
    }

    @Override
    public long count(long tenantId, Long shopId, Long userId, Integer status, Integer type) {
        return orderMapper.selectCount(queryOf(tenantId, shopId, userId, status, type));
    }

    /**
     * 分页查询条件构造（shopId/userId/status/type 全部可选）。
     */
    private LambdaQueryWrapper<AftersaleOrderPO> queryOf(long tenantId, Long shopId, Long userId,
                                                         Integer status, Integer type) {
        LambdaQueryWrapper<AftersaleOrderPO> wrapper = new LambdaQueryWrapper<AftersaleOrderPO>()
                .eq(AftersaleOrderPO::getTenantId, tenantId);
        if (shopId != null) {
            wrapper.eq(AftersaleOrderPO::getShopId, shopId);
        }
        if (userId != null) {
            wrapper.eq(AftersaleOrderPO::getUserId, userId);
        }
        if (status != null) {
            wrapper.eq(AftersaleOrderPO::getStatus, status);
        }
        if (type != null) {
            wrapper.eq(AftersaleOrderPO::getType, type);
        }
        return wrapper;
    }

    private AftersaleOrder loadWithItems(AftersaleOrderPO po) {
        List<AftersaleItemPO> itemPOs = itemMapper.findByAftersaleId(po.getTenantId(), po.getShopId(), po.getId());
        return toDomain(po, itemPOs);
    }

    private AftersaleOrder toDomain(AftersaleOrderPO po, List<AftersaleItemPO> itemPOs) {
        AftersaleOrder order = AftersaleOrder.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleNo(po.getAftersaleNo())
                .orderId(po.getOrderId())
                .orderNo(po.getOrderNo())
                .userId(po.getUserId())
                .currency(po.getCurrency())
                .type(AftersaleType.fromCode(po.getType()))
                .status(AftersaleStatus.fromCode(po.getStatus()))
                .reasonCode(po.getReasonCode())
                .reasonDesc(po.getReasonDesc())
                .rejectReason(po.getRejectReason())
                .applyAmount(po.getApplyAmount())
                .approvedAmount(po.getApprovedAmount())
                .refundingAmount(po.getRefundingAmount())
                .refundedAmount(po.getRefundedAmount())
                .version(po.getVersion())
                .appliedAt(po.getAppliedAt())
                .approvedAt(po.getApprovedAt())
                .completedAt(po.getCompletedAt())
                .cancelledAt(po.getCancelledAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .items(new java.util.ArrayList<>())
                .build();
        itemPOs.stream().map(this::toItemDomain).sorted(Comparator.comparing(AftersaleItem::getId))
                .forEach(order.getItems()::add);
        return order;
    }

    private AftersaleItem toItemDomain(AftersaleItemPO po) {
        return AftersaleItem.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .orderItemId(po.getOrderItemId())
                .skuId(po.getSkuId())
                .productName(po.getProductName())
                .skuName(po.getSkuName())
                .skuImage(po.getSkuImage())
                .unitPrice(po.getUnitPrice())
                .originalAmount(po.getOriginalAmount())
                .discountAmount(po.getDiscountAmount())
                .payableAmount(po.getPayableAmount())
                .applyQty(po.getApplyQty())
                .approvedQty(po.getApprovedQty())
                .refundingQty(po.getRefundingQty())
                .refundedQty(po.getRefundedQty())
                .applyAmount(po.getApplyAmount())
                .approvedAmount(po.getApprovedAmount())
                .refundingAmount(po.getRefundingAmount())
                .refundedAmount(po.getRefundedAmount())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private AftersaleOrderPO toOrderPO(AftersaleOrder order) {
        AftersaleOrderPO po = new AftersaleOrderPO();
        po.setId(order.getId() == null ? IdWorker.getId() : order.getId());
        po.setTenantId(order.getTenantId());
        po.setShopId(order.getShopId());
        po.setAftersaleNo(order.getAftersaleNo());
        po.setOrderId(order.getOrderId());
        po.setOrderNo(order.getOrderNo());
        po.setUserId(order.getUserId());
        po.setCurrency(order.getCurrency());
        po.setType(order.getType() == null ? null : order.getType().code());
        po.setStatus(order.getStatus() == null ? null : order.getStatus().code());
        po.setReasonCode(order.getReasonCode());
        po.setReasonDesc(order.getReasonDesc());
        po.setRejectReason(order.getRejectReason());
        po.setApplyAmount(order.getApplyAmount());
        po.setApprovedAmount(order.getApprovedAmount());
        po.setRefundingAmount(order.getRefundingAmount());
        po.setRefundedAmount(order.getRefundedAmount());
        po.setVersion(order.getVersion());
        po.setAppliedAt(order.getAppliedAt());
        po.setApprovedAt(order.getApprovedAt());
        po.setCompletedAt(order.getCompletedAt());
        po.setCancelledAt(order.getCancelledAt());
        return po;
    }

    private AftersaleItemPO toItemPO(AftersaleItem item) {
        AftersaleItemPO po = new AftersaleItemPO();
        po.setId(item.getId() == null ? IdWorker.getId() : item.getId());
        po.setTenantId(item.getTenantId());
        po.setShopId(item.getShopId());
        po.setAftersaleId(item.getAftersaleId());
        po.setOrderItemId(item.getOrderItemId());
        po.setSkuId(item.getSkuId());
        po.setProductName(item.getProductName());
        po.setSkuName(item.getSkuName());
        po.setSkuImage(item.getSkuImage());
        po.setUnitPrice(item.getUnitPrice());
        po.setOriginalAmount(item.getOriginalAmount());
        po.setDiscountAmount(item.getDiscountAmount());
        po.setPayableAmount(item.getPayableAmount());
        po.setApplyQty(item.getApplyQty());
        po.setApprovedQty(item.getApprovedQty());
        po.setRefundingQty(item.getRefundingQty());
        po.setRefundedQty(item.getRefundedQty());
        po.setApplyAmount(item.getApplyAmount());
        po.setApprovedAmount(item.getApprovedAmount());
        po.setRefundingAmount(item.getRefundingAmount());
        po.setRefundedAmount(item.getRefundedAmount());
        return po;
    }
}
