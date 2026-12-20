package com.kemall.fulfill.fulfillment.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 履约单聚合（fulfillment_order）：一笔交易店铺订单对应一张履约单。
 *
 * <p>聚合整体加载：主记录 + 商品明细 + 收货地址快照。
 * 数量口径：total = 应履约总数量；shipped 只增不减；cancelled 仅能取消发货前数量。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FulfillmentOrder {

    private Long id;

    private Long tenantId;

    private Long shopId;

    /** 履约单号（FO + 雪花ID） */
    private String fulfillmentNo;

    /** Trade 订单 ID（跨服务外部引用，uk_tenant_order 保证一单一履约单） */
    private Long orderId;

    /** Trade 订单号快照 */
    private String orderNo;

    /** 消费者用户 ID */
    private Long userId;

    private FulfillmentStatus status;

    private Long totalQuantity;

    private Long shippedQuantity;

    private Long receivedQuantity;

    private Long cancelledQuantity;

    private LocalDateTime startedAt;

    private LocalDateTime allShippedAt;

    private LocalDateTime completedAt;

    private LocalDateTime canceledAt;

    private Integer cancelReasonType;

    private String cancelReason;

    private Integer cancelledByType;

    private Long cancelledBy;

    private Integer version;

    private String remark;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** 商品明细（按 orderItemId 升序） */
    private List<FulfillmentOrderItem> items;

    /** 收货地址快照（可为空：历史订单缺少快照时发货前需补录） */
    private FulfillmentReceiver receiver;

    /**
     * 由订单已支付事件新建履约单：状态 10 待履约，发货/签收/取消计数归零。
     *
     * @param items 已绑定 fulfillmentOrderId 的明细，数量均为应履约数量
     */
    public static FulfillmentOrder create(Long id, Long tenantId, Long shopId, String fulfillmentNo,
                                          Long orderId, String orderNo, Long userId,
                                          List<FulfillmentOrderItem> items, FulfillmentReceiver receiver,
                                          String remark) {
        long total = items == null ? 0L
                : items.stream().mapToLong(item -> item.getRequiredQuantity() == null
                        ? 0L : item.getRequiredQuantity()).sum();
        return FulfillmentOrder.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .fulfillmentNo(fulfillmentNo)
                .orderId(orderId)
                .orderNo(orderNo)
                .userId(userId)
                .status(FulfillmentStatus.PENDING)
                .totalQuantity(total)
                .shippedQuantity(0L)
                .receivedQuantity(0L)
                .cancelledQuantity(0L)
                .startedAt(LocalDateTime.now())
                .version(0)
                .remark(remark)
                .items(items)
                .receiver(receiver == null ? null : receiver.attach(null, id))
                .build();
    }

    /**
     * 全单待发货数量 = 应履约总量 - 已发货 - 已取消。
     */
    public long pendingQuantity() {
        long total = totalQuantity == null ? 0L : totalQuantity;
        long shipped = shippedQuantity == null ? 0L : shippedQuantity;
        long cancelled = cancelledQuantity == null ? 0L : cancelledQuantity;
        return total - shipped - cancelled;
    }
}
