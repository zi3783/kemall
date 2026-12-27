package com.kemall.trade.order.domain.model;

import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 店铺子订单聚合根（trade_order）。
 *
 * <p>聚合边界：订单明细（trade_order_item）、优惠分摊（order_discount）、
 * 支付记录（order_payment_record）随本聚合一起加载与持久化；
 * 订单组以 {@code orderGroupId} 弱引用（NULL 表示独立订单），
 * 库存预占以 {@code reservationId} 弱引用（跨服务引用，无跨服务外键）。</p>
 *
 * <p>状态机由 {@link OrderStatus} 定义，本聚合负责在业务动作中强制迁移合法性；
 * 金额运算收敛在 {@link OrderAmount} 值对象内。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeOrder {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long userId;

    /** 订单组 ID；NULL 表示独立订单 */
    private Long orderGroupId;

    private String orderNo;

    /** 币种 ISO 4217；单订单单币种，跨店铺金额不汇总 */
    private String currency;

    private OrderStatus status;

    private PayStatus payStatus;

    private FulfillmentStatus fulfillmentStatus;

    private CancelStatus cancelStatus;

    /** 订单金额（原价/优惠/应付/实付/退款，单位分） */
    private OrderAmount amount;

    private Integer cancelReasonType;

    private String cancelReason;

    private CancelTriggerSource cancelRequestedByType;

    private Long cancelRequestedBy;

    private LocalDateTime cancelRequestedAt;

    private LocalDateTime cancelCompletedAt;

    /** 子订单支付截止时间（超时关闭依据） */
    private LocalDateTime paymentDeadline;

    /** 当前超时事件 ID（Kafka 延迟消息业务键） */
    private String timeoutEventId;

    private TimeoutMessageStatus timeoutMessageStatus;

    /** Inventory 预占 ID（跨服务引用） */
    private Long reservationId;

    private OrderReservationStatus reservationStatus;

    private LocalDateTime deductedAt;

    /** 营销结算试算批次号（跨服务引用，便于优惠追溯与对账） */
    private String marketingCalculationNo;

    /** 订单来源：1 普通下单 2 秒杀下单 */
    private Integer orderSource;

    /** 秒杀请求号（orderSource=2 时必填，唯一键防重） */
    private String seckillRequestNo;

    /** 秒杀活动 ID */
    private Long seckillActivityId;

    /** 秒杀商品 ID（seckill_sku.id） */
    private Long seckillSkuId;

    /** 订单来源：普通下单 */
    public static final int SOURCE_NORMAL = 1;

    /** 订单来源：秒杀下单 */
    public static final int SOURCE_SECKILL = 2;

    /** 乐观锁版本（common-data OptimisticLockerInnerInterceptor） */
    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** 聚合内实体：订单明细 */
    private List<TradeOrderItem> items;

    /** 聚合内实体：优惠分摊 */
    private List<OrderDiscount> discounts;

    /** 聚合内实体：支付记录 */
    private List<OrderPaymentRecord> paymentRecords;

    // ------------------------------------------------------------------
    // 创建
    // ------------------------------------------------------------------

    /**
     * 新建订单：初始状态 10 待库存，等待库存预占。
     */
    public static TradeOrder create(Long id, Long tenantId, Long shopId, Long userId,
                                    Long orderGroupId, String orderNo, String currency,
                                    LocalDateTime paymentDeadline) {
        TradeOrder order = TradeOrder.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .userId(userId)
                .orderGroupId(orderGroupId)
                .orderNo(orderNo)
                .currency(currency)
                .status(OrderStatus.AWAITING_STOCK)
                .payStatus(PayStatus.UNPAID)
                .fulfillmentStatus(FulfillmentStatus.NONE)
                .cancelStatus(CancelStatus.NONE)
                .amount(OrderAmount.zero())
                .paymentDeadline(paymentDeadline)
                .timeoutMessageStatus(TimeoutMessageStatus.NOT_DISPATCHED)
                .reservationStatus(OrderReservationStatus.NONE)
                .orderSource(SOURCE_NORMAL)
                .version(0)
                .items(new ArrayList<>())
                .discounts(new ArrayList<>())
                .paymentRecords(new ArrayList<>())
                .build();
        return order;
    }

    /**
     * 添加明细并校验租户/店铺/订单归属一致，金额由明细推导。
     */
    public void attachItem(TradeOrderItem item) {
        assertOwned(item.getTenantId(), item.getShopId(), item.getOrderId());
        if (this.items == null) {
            this.items = new ArrayList<>();
        }
        boolean duplicateSku = this.items.stream().anyMatch(i -> i.getSkuId().equals(item.getSkuId()));
        if (duplicateSku) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("skuId", String.valueOf(item.getSkuId()), "rule", "duplicate sku in one order"));
        }
        this.items.add(item);
        // 明细金额汇总为订单金额：total=Σ原价，discount=Σ优惠，payable=Σ应付
        long total = 0;
        long discount = 0;
        long payable = 0;
        for (TradeOrderItem line : this.items) {
            total += line.getOriginalAmount();
            discount += line.getDiscountAmount();
            payable += line.getPayableAmount();
        }
        this.amount = OrderAmount.ofParts(total, discount, payable,
                this.amount == null ? 0 : this.amount.paidAmount(),
                this.amount == null ? 0 : this.amount.refundedAmount());
    }

    /**
     * 添加优惠分摊并校验归属一致。
     */
    public void attachDiscount(OrderDiscount discount) {
        assertOwned(discount.getTenantId(), discount.getShopId(), discount.getOrderId());
        if (discount.getOrderItemId() != null) {
            boolean itemExists = this.items != null && this.items.stream()
                    .anyMatch(i -> i.getId().equals(discount.getOrderItemId()));
            if (!itemExists) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                        Map.of("orderItemId", String.valueOf(discount.getOrderItemId())));
            }
        }
        if (this.discounts == null) {
            this.discounts = new ArrayList<>();
        }
        this.discounts.add(discount);
    }

    /**
     * 添加支付记录并校验归属一致。
     */
    public void attachPaymentRecord(OrderPaymentRecord record) {
        assertOwned(record.getTenantId(), record.getShopId(), record.getOrderId());
        if (this.paymentRecords == null) {
            this.paymentRecords = new ArrayList<>();
        }
        this.paymentRecords.add(record);
    }

    // ------------------------------------------------------------------
    // 库存预占（跨服务结果投影）
    // ------------------------------------------------------------------

    /**
     * 预占成功：10 待库存 → 20 待支付，记录预占单引用。
     */
    public void markReserved(Long reservationId) {
        this.status.assertCanTransitionTo(OrderStatus.AWAITING_PAYMENT);
        this.reservationId = reservationId;
        this.reservationStatus = OrderReservationStatus.RESERVED;
        this.status = OrderStatus.AWAITING_PAYMENT;
    }

    /**
     * 预占失败：10 待库存 → 60 已取消（未支付，无预占需要释放）。
     */
    public void markReservationFailed() {
        this.status.assertCanTransitionTo(OrderStatus.CANCELLED);
        this.status = OrderStatus.CANCELLED;
    }

    /**
     * 预占已扣减：支付成功后的库存扣减结果投影（1 已预占 → 2 已扣减）。
     */
    public void markReservationDeducted(LocalDateTime deductedAt) {
        if (this.reservationStatus != OrderReservationStatus.RESERVED) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_RESERVATION_STATE_INVALID,
                    Map.of("reservationStatus", String.valueOf(this.reservationStatus)));
        }
        this.reservationStatus = OrderReservationStatus.DEDUCTED;
        this.deductedAt = deductedAt;
    }

    /**
     * 预占已释放：未支付取消/关闭后的释放结果投影（1 已预占 → 3 已释放）。
     */
    public void markReservationReleased() {
        if (this.reservationStatus != OrderReservationStatus.RESERVED) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_RESERVATION_STATE_INVALID,
                    Map.of("reservationStatus", String.valueOf(this.reservationStatus)));
        }
        this.reservationStatus = OrderReservationStatus.RELEASED;
    }

    /**
     * 预占已过期：inventory 过期释放任务的结果投影（1 已预占 → 4 已过期）。
     */
    public void markReservationExpired() {
        if (this.reservationStatus != OrderReservationStatus.RESERVED) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_RESERVATION_STATE_INVALID,
                    Map.of("reservationStatus", String.valueOf(this.reservationStatus)));
        }
        this.reservationStatus = OrderReservationStatus.EXPIRED;
    }

    /**
     * 预占结果未知：RPC 结果未知时置 5，等待同一幂等身份重放确认（DDL 实现约束 5）。
     */
    public void markReservationUnknown() {
        if (this.reservationStatus != OrderReservationStatus.RESERVED
                && this.reservationStatus != OrderReservationStatus.DEDUCTED) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_RESERVATION_STATE_INVALID,
                    Map.of("reservationStatus", String.valueOf(this.reservationStatus)));
        }
        this.reservationStatus = OrderReservationStatus.UNKNOWN;
    }

    // ------------------------------------------------------------------
    // 支付与履约
    // ------------------------------------------------------------------

    /**
     * 支付入账：20 待支付下累计实付；全额支付则 20 → 30 已支付。
     */
    public void markPaid(long paidDelta) {
        if (this.status != OrderStatus.AWAITING_PAYMENT) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("status", String.valueOf(this.status)));
        }
        OrderAmount next = this.amount.applyPayment(paidDelta);
        this.amount = next;
        if (next.remainingPayable() == 0) {
            this.payStatus = PayStatus.PAID;
            this.status = OrderStatus.PAID;
        } else {
            this.payStatus = PayStatus.PARTIALLY_PAID;
        }
    }

    /**
     * 开始履约：30 已支付 → 40 履约中。
     */
    public void startFulfillment() {
        this.status.assertCanTransitionTo(OrderStatus.FULFILLING);
        this.status = OrderStatus.FULFILLING;
    }

    /**
     * 履约进度更新：40 履约中下推进 1 部分履约 / 2 已发货。
     */
    public void updateFulfillmentProgress(FulfillmentStatus target) {
        if (this.status != OrderStatus.FULFILLING) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("status", String.valueOf(this.status)));
        }
        if (target != FulfillmentStatus.PARTIAL && target != FulfillmentStatus.SHIPPED) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("fulfillmentStatus", String.valueOf(target)));
        }
        this.fulfillmentStatus = target;
    }

    /**
     * 确认收货：40 履约中 → 50 已完成，履约状态置 3 已完成（终态）。
     */
    public void confirmReceipt() {
        this.status.assertCanTransitionTo(OrderStatus.COMPLETED);
        this.fulfillmentStatus = FulfillmentStatus.COMPLETED;
        this.status = OrderStatus.COMPLETED;
    }

    // ------------------------------------------------------------------
    // 退款（SKU 维度，部分退款不改变主状态）
    // ------------------------------------------------------------------

    /**
     * 退款入账：累计退款金额。允许 30 已支付 / 40 履约中（独立退款）
     * 与 80 取消中（取消流程内的退款）。
     *
     * <p>部分退款不迁移主状态；退满全额后由 {@code confirmCancelledAfterRefund}
     * 完成取消终态。</p>
     */
    public void applyRefundAmount(long refundDelta) {
        if (this.status != OrderStatus.PAID && this.status != OrderStatus.FULFILLING
                && this.status != OrderStatus.CANCELLING) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("status", String.valueOf(this.status), "phase", "refund"));
        }
        this.amount = this.amount.applyRefund(refundDelta);
    }

    /**
     * 剩余可退金额 = 实付 - 已退。
     */
    public long remainingRefundable() {
        return this.amount.paidAmount() - this.amount.refundedAmount();
    }

    /**
     * 是否已全额退款（实付 &gt; 0 且已退 == 实付）。
     */
    public boolean isFullyRefunded() {
        return this.amount.paidAmount() > 0
                && this.amount.refundedAmount() == this.amount.paidAmount();
    }

    // ------------------------------------------------------------------
    // 取消/关闭
    // ------------------------------------------------------------------

    /**
     * 受理取消申请：可取消状态（10/20/30/40）→ 80 取消中。
     *
     * <p>资格判断（状态 + 取消状态）由 {@code CancelEligibilityPolicy} 在应用层
     * 调用本方法前完成，此处做状态机兜底校验。</p>
     */
    public void requestCancel(CancelTriggerSource source, Long operatorId,
                              Integer reasonType, String reason, LocalDateTime requestedAt) {
        if (!this.status.isCancellableState()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_CANCEL_INELIGIBLE,
                    Map.of("orderNo", String.valueOf(this.orderNo),
                            "status", String.valueOf(this.status)));
        }
        if (!this.cancelStatus.isRequestable()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_CANCEL_ALREADY_REQUESTED,
                    Map.of("orderNo", String.valueOf(this.orderNo)));
        }
        this.status.assertCanTransitionTo(OrderStatus.CANCELLING);
        this.status = OrderStatus.CANCELLING;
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
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("cancelStatus", String.valueOf(this.cancelStatus)));
        }
        this.cancelStatus = CancelStatus.PROCESSING;
    }

    /**
     * 取消流程异常待恢复：cancel_status → 4（状态保持 80 取消中，等待重试/人工）。
     */
    public void markCancelFailed() {
        if (!this.cancelStatus.isInProgress()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("cancelStatus", String.valueOf(this.cancelStatus)));
        }
        this.cancelStatus = CancelStatus.FAILED_PENDING_RECOVERY;
    }

    /**
     * 未支付关闭完成：80 取消中 → 70 已关闭（超时关闭终态），
     * 附带预占释放投影；退款由 Pay 侧完成后才允许走 {@code confirmCancelledAfterRefund}。
     */
    public void confirmClosedAfterRelease(LocalDateTime completedAt) {
        this.status.assertCanTransitionTo(OrderStatus.CLOSED);
        if (this.reservationStatus == OrderReservationStatus.RESERVED) {
            this.reservationStatus = OrderReservationStatus.RELEASED;
        }
        this.status = OrderStatus.CLOSED;
        this.cancelStatus = CancelStatus.SUCCEEDED;
        this.cancelCompletedAt = completedAt;
    }

    /**
     * 已支付取消完成：80 取消中 → 60 已取消（退款成功 + 库存补偿入库之后）。
     */
    public void confirmCancelledAfterRefund(LocalDateTime completedAt) {
        this.status.assertCanTransitionTo(OrderStatus.CANCELLED);
        this.status = OrderStatus.CANCELLED;
        this.cancelStatus = CancelStatus.SUCCEEDED;
        this.cancelCompletedAt = completedAt;
    }

    /**
     * 系统超时关闭：20 待支付 → 70 已关闭（终态），附带预占释放投影。
     * 取消人标记为系统（4），原因固定为支付超时。
     */
    public void closeByTimeout(LocalDateTime closedAt) {
        this.status.assertCanTransitionTo(OrderStatus.CLOSED);
        if (this.reservationStatus == OrderReservationStatus.RESERVED) {
            this.reservationStatus = OrderReservationStatus.RELEASED;
        }
        this.status = OrderStatus.CLOSED;
        this.cancelStatus = CancelStatus.SUCCEEDED;
        this.cancelRequestedByType = CancelTriggerSource.SYSTEM;
        this.cancelReason = "支付超时，系统自动关闭";
        this.cancelRequestedAt = closedAt;
        this.cancelCompletedAt = closedAt;
    }

    // ------------------------------------------------------------------
    // 超时消息
    // ------------------------------------------------------------------

    /**
     * 绑定超时事件 ID（创建订单后投递 Kafka 延迟消息）。
     */
    public void bindTimeoutEvent(String timeoutEventId) {
        this.timeoutEventId = timeoutEventId;
        this.timeoutMessageStatus = TimeoutMessageStatus.NOT_DISPATCHED;
    }

    public void markTimeoutMessageDispatched() {
        this.timeoutMessageStatus = TimeoutMessageStatus.DISPATCHED;
    }

    public void markTimeoutMessageDispatchFailed() {
        this.timeoutMessageStatus = TimeoutMessageStatus.DISPATCH_FAILED;
    }

    // ------------------------------------------------------------------
    // 私有校验
    // ------------------------------------------------------------------

    private void assertOwned(Long tenantId, Long shopId, Long orderId) {
        if (!this.tenantId.equals(tenantId) || !this.shopId.equals(shopId)) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", "tenant/shop mismatch"));
        }
        if (orderId != null && this.id != null && !this.id.equals(orderId)) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", "order mismatch"));
        }
    }
}
