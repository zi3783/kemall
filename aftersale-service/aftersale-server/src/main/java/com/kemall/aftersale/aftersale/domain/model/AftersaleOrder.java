package com.kemall.aftersale.aftersale.domain.model;

import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 售后单聚合根（aftersale_order + aftersale_item）。
 *
 * <p>金额四段（apply/approved/refunding/refunded）恒等于明细同名字段之和，
 * 由应用在事务内（主单行锁 + 明细行锁顺序加锁）维护，DB CHECK 守恒兜底。
 * 状态迁移统一走 {@link AftersaleStatus#assertCanTransitionTo}。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleOrder {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private String aftersaleNo;

    /** Trade 订单 ID */
    private Long orderId;

    /** Trade 订单号快照 */
    private String orderNo;

    private Long userId;

    private String currency;

    private AftersaleType type;

    private AftersaleStatus status;

    private String reasonCode;

    private String reasonDesc;

    /** 审核拒绝原因 */
    private String rejectReason;

    private Long applyAmount;

    private Long approvedAmount;

    private Long refundingAmount;

    private Long refundedAmount;

    /** 乐观锁版本号 */
    private Integer version;

    private LocalDateTime appliedAt;

    private LocalDateTime approvedAt;

    private LocalDateTime completedAt;

    private LocalDateTime cancelledAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** 聚合内明细 */
    @Builder.Default
    private List<AftersaleItem> items = new ArrayList<>();

    // ------------------------------------------------------------------
    // 工厂
    // ------------------------------------------------------------------

    /**
     * 申请创建售后单（快照来源 Trade 订单，禁止查询现价）。
     */
    public static AftersaleOrder apply(Long id, Long tenantId, Long shopId, String aftersaleNo,
                                       Long orderId, String orderNo, Long userId, String currency,
                                       AftersaleType type, String reasonCode, String reasonDesc,
                                       List<AftersaleItem> items, LocalDateTime appliedAt) {
        if (items == null || items.isEmpty()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_ITEM_INVALID);
        }
        long totalApplyAmount = items.stream().mapToLong(AftersaleItem::getApplyAmount).sum();
        AftersaleOrder order = AftersaleOrder.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .aftersaleNo(aftersaleNo)
                .orderId(orderId)
                .orderNo(orderNo)
                .userId(userId)
                .currency(currency == null ? "CNY" : currency)
                .type(type)
                .status(AftersaleStatus.APPLYING)
                .reasonCode(reasonCode)
                .reasonDesc(reasonDesc)
                .applyAmount(totalApplyAmount)
                .approvedAmount(0L)
                .refundingAmount(0L)
                .refundedAmount(0L)
                .version(0)
                .appliedAt(appliedAt)
                .items(new ArrayList<>(items))
                .build();
        order.items.forEach(item -> item.setAftersaleId(id));
        return order;
    }

    // ------------------------------------------------------------------
    // 状态迁移
    // ------------------------------------------------------------------

    /**
     * 迁移状态（状态机校验失败抛业务异常）。
     */
    public void transitionTo(AftersaleStatus target, LocalDateTime now) {
        this.status.assertCanTransitionTo(target);
        this.status = target;
        switch (target) {
            case APPROVED -> this.approvedAt = now;
            case COMPLETED -> this.completedAt = now;
            case CANCELLED -> this.cancelledAt = now;
            default -> {
                // 其余时间戳由对应业务字段承载
            }
        }
    }

    /**
     * 审核拒绝。
     */
    public void reject(String rejectReason, LocalDateTime now) {
        transitionTo(AftersaleStatus.REJECTED, now);
        this.rejectReason = rejectReason;
    }

    // ------------------------------------------------------------------
    // 金额推进（明细求和回填主单）
    // ------------------------------------------------------------------

    /**
     * 审核通过：明细按 orderItemId 升序累加通过数量/金额，主单金额重算。
     */
    public void approve(Map<Long, Long> approvedQtyByItemId, Map<Long, Long> approvedAmountByItemId,
                        LocalDateTime now) {
        transitionTo(AftersaleStatus.APPROVED, now);
        for (AftersaleItem item : sortedItems()) {
            Long qty = approvedQtyByItemId.get(item.getId());
            Long amount = approvedAmountByItemId.get(item.getId());
            if (qty != null && amount != null) {
                item.approve(qty, amount);
            }
        }
        recalcAmounts();
    }

    /**
     * 一轮审核（多轮部分通过口径）：通过明细累加数量/金额（上限校验）并重算主单金额；
     * 累计通过数量达到全部申请数量时整单迁移 20 审核通过。
     *
     * <p>金额缺省时按申请口径同比例分摊（apply_amount × 通过数量 ÷ 申请数量，整除），
     * 整除损失留在未通过部分。</p>
     *
     * @return 整单是否审核完成（全部明细通过）
     */
    public boolean approveRound(Map<Long, Long> approvedQtyByItemId,
                                Map<Long, Long> approvedAmountByItemId, LocalDateTime now) {
        boolean changed = false;
        for (AftersaleItem item : sortedItems()) {
            Long qty = approvedQtyByItemId.get(item.getId());
            Long amount = approvedAmountByItemId.get(item.getId());
            if (qty == null || qty <= 0) {
                continue;
            }
            long proportional = nz(item.getApplyAmount()) * qty / Math.max(1L, nz(item.getApplyQty()));
            item.approve(qty, amount == null ? proportional : amount);
            changed = true;
        }
        recalcAmounts();
        boolean allApproved = items.stream().allMatch(
                item -> nz(item.getApprovedQty()) >= nz(item.getApplyQty()));
        if (allApproved) {
            transitionTo(AftersaleStatus.APPROVED, now);
        }
        return allApproved;
    }

    /**
     * 退款编排发起：明细转入退款处理中，主单金额重算并迁移 90 退款中。
     */
    public void startRefund(Map<Long, Long> refundQtyByItemId, Map<Long, Long> refundAmountByItemId,
                            LocalDateTime now) {
        transitionTo(AftersaleStatus.REFUNDING, now);
        for (AftersaleItem item : sortedItems()) {
            Long qty = refundQtyByItemId.get(item.getId());
            Long amount = refundAmountByItemId.get(item.getId());
            if (qty != null && qty > 0) {
                item.startRefunding(qty, amount == null ? 0L : amount);
            }
        }
        recalcAmounts();
    }

    /**
     * 退款成功回填：明细 refunding → refunded，主单金额重算。
     */
    public void markRefunded(Map<Long, Long> refundedQtyByItemId, Map<Long, Long> refundedAmountByItemId) {
        for (AftersaleItem item : sortedItems()) {
            Long qty = refundedQtyByItemId.get(item.getId());
            Long amount = refundedAmountByItemId.get(item.getId());
            if (qty != null && qty > 0) {
                item.markRefunded(qty, amount == null ? 0L : amount);
            }
        }
        recalcAmounts();
    }

    /**
     * 退款失败回滚：明细处理中数量回滚，主单金额重算。
     */
    public void rollbackRefund(Map<Long, Long> rollbackQtyByItemId, Map<Long, Long> rollbackAmountByItemId) {
        for (AftersaleItem item : sortedItems()) {
            Long qty = rollbackQtyByItemId.get(item.getId());
            Long amount = rollbackAmountByItemId.get(item.getId());
            if (qty != null && qty > 0) {
                item.rollbackRefunding(qty, amount == null ? 0L : amount);
            }
        }
        recalcAmounts();
    }

    /**
     * 重算主单金额四段 = 明细之和。
     */
    public void recalcAmounts() {
        this.applyAmount = items.stream().mapToLong(i -> nz(i.getApplyAmount())).sum();
        this.approvedAmount = items.stream().mapToLong(i -> nz(i.getApprovedAmount())).sum();
        this.refundingAmount = items.stream().mapToLong(i -> nz(i.getRefundingAmount())).sum();
        this.refundedAmount = items.stream().mapToLong(i -> nz(i.getRefundedAmount())).sum();
    }

    /**
     * 归属校验：消费者仅可操作本人售后单。
     */
    public void assertOwnedBy(Long userId) {
        if (!this.userId.equals(userId)) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_OWNERSHIP_INVALID);
        }
    }

    /**
     * 明细按 ID 升序（防死锁约定：多行操作固定顺序）。
     */
    public List<AftersaleItem> sortedItems() {
        items.sort(Comparator.comparing(AftersaleItem::getId));
        return items;
    }

    /**
     * 按明细 ID 索引。
     */
    public Map<Long, AftersaleItem> itemsById() {
        return items.stream().collect(Collectors.toMap(AftersaleItem::getId, Function.identity()));
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
