package com.kemall.trade.ordergroup.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kemall.trade.order.domain.model.CancelStatus;
import com.kemall.trade.order.domain.model.CancelTriggerSource;
import com.kemall.trade.order.domain.model.OrderAmount;
import com.kemall.trade.order.domain.model.PayStatus;
import com.kemall.trade.ordergroup.domain.exception.OrderGroupBusinessException;
import com.kemall.trade.ordergroup.domain.exception.OrderGroupErrorCode;
import com.kemall.trade.ordergroup.domain.model.OrderGroupStatus;
import com.kemall.trade.ordergroup.domain.model.TradeOrderGroup;
import com.kemall.trade.ordergroup.domain.repository.OrderGroupRepository;
import com.kemall.trade.ordergroup.infrastructure.persistence.entity.TradeOrderGroupPO;
import com.kemall.trade.ordergroup.infrastructure.persistence.mapper.TradeOrderGroupMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;

/**
 * 订单组聚合仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class OrderGroupRepositoryImpl implements OrderGroupRepository {

    private final TradeOrderGroupMapper groupMapper;

    @Override
    public void save(TradeOrderGroup group) {
        groupMapper.insert(toPO(group));
    }

    @Override
    public void update(TradeOrderGroup group) {
        int rows = groupMapper.updateById(toPO(group));
        if (rows == 0) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_CONCURRENT_MODIFIED,
                    Map.of("groupNo", String.valueOf(group.getGroupNo())));
        }
    }

    @Override
    public Optional<TradeOrderGroup> findByGroupNo(long tenantId, String groupNo) {
        return Optional.ofNullable(groupMapper.selectByGroupNo(tenantId, groupNo)).map(this::toDomain);
    }

    @Override
    public Optional<TradeOrderGroup> findByGroupNoForUpdate(long tenantId, String groupNo) {
        return Optional.ofNullable(groupMapper.selectByGroupNoForUpdate(tenantId, groupNo)).map(this::toDomain);
    }

    @Override
    public Optional<TradeOrderGroup> findById(long tenantId, long groupId) {
        TradeOrderGroupPO po = groupMapper.selectById(groupId);
        if (po == null || !Long.valueOf(tenantId).equals(po.getTenantId())) {
            return Optional.empty();
        }
        return Optional.of(toDomain(po));
    }

    @Override
    public Optional<TradeOrderGroup> findByIdForUpdate(long tenantId, long groupId) {
        return Optional.ofNullable(groupMapper.selectByIdForUpdate(tenantId, groupId)).map(this::toDomain);
    }

    @Override
    public PageSlice pageByUser(long tenantId, long userId, long page, long size) {
        Page<TradeOrderGroupPO> mpPage = new Page<>(page, size);
        Page<TradeOrderGroupPO> result = groupMapper.selectPage(mpPage,
                Wrappers.<TradeOrderGroupPO>lambdaQuery()
                        .eq(TradeOrderGroupPO::getTenantId, tenantId)
                        .eq(TradeOrderGroupPO::getUserId, userId)
                        .orderByDesc(TradeOrderGroupPO::getId));
        return new PageSlice(result.getRecords().stream().map(this::toDomain).toList(),
                result.getTotal());
    }

    private TradeOrderGroupPO toPO(TradeOrderGroup group) {
        TradeOrderGroupPO po = new TradeOrderGroupPO();
        po.setId(group.getId());
        po.setTenantId(group.getTenantId());
        po.setUserId(group.getUserId());
        po.setGroupNo(group.getGroupNo());
        po.setCurrency(group.getCurrency());
        po.setStatus(group.getStatus() == null ? null : group.getStatus().code());
        po.setPayStatus(group.getPayStatus() == null ? null : group.getPayStatus().code());
        po.setOrderCount(group.getOrderCount());
        OrderAmount amount = group.getAmount() == null ? OrderAmount.zero() : group.getAmount();
        po.setTotalAmount(amount.totalAmount());
        po.setDiscountAmount(amount.discountAmount());
        po.setPayableAmount(amount.payableAmount());
        po.setPaidAmount(amount.paidAmount());
        po.setRefundedAmount(amount.refundedAmount());
        po.setRefundingAmount(amount.refundingAmount());
        po.setCancelStatus(group.getCancelStatus() == null ? null : group.getCancelStatus().code());
        po.setCancelReasonType(group.getCancelReasonType());
        po.setCancelReason(group.getCancelReason());
        po.setCancelRequestedByType(group.getCancelRequestedByType() == null
                ? null : group.getCancelRequestedByType().code());
        po.setCancelRequestedBy(group.getCancelRequestedBy());
        po.setCancelRequestedAt(group.getCancelRequestedAt());
        po.setCancelCompletedAt(group.getCancelCompletedAt());
        po.setVersion(group.getVersion());
        return po;
    }

    private TradeOrderGroup toDomain(TradeOrderGroupPO po) {
        return TradeOrderGroup.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .userId(po.getUserId())
                .groupNo(po.getGroupNo())
                .currency(po.getCurrency())
                .status(OrderGroupStatus.fromCode(po.getStatus()))
                .payStatus(PayStatus.fromCode(po.getPayStatus()))
                .orderCount(po.getOrderCount())
                .amount(OrderAmount.ofParts(po.getTotalAmount(), po.getDiscountAmount(),
                        po.getPayableAmount(), po.getPaidAmount(), po.getRefundedAmount(),
                        po.getRefundingAmount()))
                .cancelStatus(CancelStatus.fromCode(po.getCancelStatus()))
                .cancelReasonType(po.getCancelReasonType())
                .cancelReason(po.getCancelReason())
                .cancelRequestedByType(po.getCancelRequestedByType() == null
                        ? null : CancelTriggerSource.fromCode(po.getCancelRequestedByType()))
                .cancelRequestedBy(po.getCancelRequestedBy())
                .cancelRequestedAt(po.getCancelRequestedAt())
                .cancelCompletedAt(po.getCancelCompletedAt())
                .version(po.getVersion())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
