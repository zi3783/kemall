package com.kemall.trace.ordergroup.domain.model;

import com.kemall.trace.order.domain.model.CancelStatus;
import com.kemall.trace.order.domain.model.CancelTriggerSource;
import com.kemall.trace.order.domain.model.OrderAmount;
import com.kemall.trace.order.domain.model.PayStatus;
import com.kemall.trace.ordergroup.domain.exception.OrderGroupBusinessException;
import com.kemall.trace.ordergroup.domain.exception.OrderGroupErrorCode;
import com.kemall.trace.ordergroup.domain.service.OrderGroupStatusAggregator;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 订单组聚合根（trade_order_group）。
 *
 * <p>订单组是同一用户同一币次下单的跨店铺聚合容器：一个订单组下挂多个店铺
 * 子订单（{@code trade_order.order_group_id} 弱引用，组级资源 shop_id=0）。
 * 组状态/支付状态/金额不独立演进，由子订单快照经聚合规则推导后回写
 * （{@link OrderGroupStatusAggregator}）。</p>
 *
 * <p>事务边界：组取消需锁定组与全部子订单并按稳定 ID 顺序处理（DDL 实现约束 1），
 * 该并发控制在应用层编排，聚合内只承载状态迁移规则。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeOrderGroup {

    private Long id;

    private Long tenantId;

    private Long userId;

    private String groupNo;

    /** 币种 ISO 4217；订单组单币种，跨币种禁止建组 */
    private String currency;

    private OrderGroupStatus status;

    private PayStatus payStatus;

    /** 组内子订单数量（建组时确定，取消不减少） */
    private Integer orderCount;

    /** 组金额（由子订单推导回写，单位分） */
    private OrderAmount amount;

    private CancelStatus cancelStatus;

    private Integer cancelReasonType;

    private String cancelReason;

    private CancelTriggerSource cancelRequestedByType;

    private Long cancelRequestedBy;

    private LocalDateTime cancelRequestedAt;

    private LocalDateTime cancelCompletedAt;

    /** 乐观锁版本 */
    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 创建订单组：初始 10 创建中，金额全零。
     */
    public static TradeOrderGroup create(Long id, Long tenantId, Long userId,
                                         String groupNo, String currency, int orderCount) {
        if (orderCount <= 0) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_CHILDREN_REQUIRED);
        }
        return TradeOrderGroup.builder()
                .id(id)
                .tenantId(tenantId)
                .userId(userId)
                .groupNo(groupNo)
                .currency(currency)
                .status(OrderGroupStatus.CREATING)
                .payStatus(PayStatus.UNPAID)
                .orderCount(orderCount)
                .amount(OrderAmount.zero())
                .cancelStatus(CancelStatus.NONE)
                .version(0)
                .build();
    }

    /**
     * 回写聚合结果：子订单状态/支付状态/金额推导值整体落组。
     */
    public void applyAggregation(OrderGroupStatusAggregator.AggregateResult result) {
        this.status = result.status();
        this.payStatus = result.payStatus();
        this.amount = result.amount();
    }

    /**
     * 受理组取消申请：组状态 → 60 取消中，取消状态 → 1 已申请。
     *
     * <p>组级与子订单级资格预检由 {@code OrderGroupCancelPolicy} 完成，
     * 此处做聚合状态兜底校验。</p>
     */
    public void requestCancel(CancelTriggerSource source, Long operatorId,
                              Integer reasonType, String reason, LocalDateTime requestedAt) {
        if (!this.status.isCancellableState()) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_STATUS_INVALID,
                    Map.of("groupNo", String.valueOf(this.groupNo),
                            "status", String.valueOf(this.status)));
        }
        if (!this.cancelStatus.isRequestable()) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_CANCEL_ALREADY_REQUESTED,
                    Map.of("groupNo", String.valueOf(this.groupNo)));
        }
        this.status = OrderGroupStatus.CANCELLING;
        this.cancelStatus = CancelStatus.REQUESTED;
        this.cancelRequestedByType = source;
        this.cancelRequestedBy = operatorId;
        this.cancelReasonType = reasonType;
        this.cancelReason = reason;
        this.cancelRequestedAt = requestedAt;
    }

    /**
     * 取消流程推进中：1 已申请 → 2 处理中。
     */
    public void markCancelProcessing() {
        if (this.cancelStatus != CancelStatus.REQUESTED) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_STATUS_INVALID,
                    Map.of("cancelStatus", String.valueOf(this.cancelStatus)));
        }
        this.cancelStatus = CancelStatus.PROCESSING;
    }

    /**
     * 取消流程异常待恢复：cancel_status → 4（状态保持 60 取消中）。
     */
    public void markCancelFailed() {
        if (!this.cancelStatus.isInProgress()) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_STATUS_INVALID,
                    Map.of("cancelStatus", String.valueOf(this.cancelStatus)));
        }
        this.cancelStatus = CancelStatus.FAILED_PENDING_RECOVERY;
    }

    /**
     * 组取消完成：60 取消中 → 70 已取消（全部子订单取消成功）。
     */
    public void confirmCancelled(LocalDateTime completedAt) {
        if (this.status != OrderGroupStatus.CANCELLING) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_STATUS_INVALID,
                    Map.of("status", String.valueOf(this.status)));
        }
        this.status = OrderGroupStatus.CANCELLED;
        this.cancelStatus = CancelStatus.SUCCEEDED;
        this.cancelCompletedAt = completedAt;
    }

    /**
     * 组取消部分达成：60 取消中 → 80 部分取消（异常恢复后出现混合终态）。
     */
    public void confirmPartiallyCancelled(LocalDateTime completedAt) {
        if (this.status != OrderGroupStatus.CANCELLING) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_STATUS_INVALID,
                    Map.of("status", String.valueOf(this.status)));
        }
        this.status = OrderGroupStatus.PARTIALLY_CANCELLED;
        this.cancelStatus = CancelStatus.SUCCEEDED;
        this.cancelCompletedAt = completedAt;
    }
}
