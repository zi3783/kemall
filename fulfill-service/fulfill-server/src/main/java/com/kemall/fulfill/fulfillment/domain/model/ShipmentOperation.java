package com.kemall.fulfill.fulfillment.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 发货操作幂等记录（shipment_operation）。
 *
 * <p>幂等身份 = (tenant_id, operation_type, idempotency_key)，唯一键兜底；
 * request_hash 绑定请求内容，同键异参重放直接被拒绝。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShipmentOperation {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private ShipmentOperationType operationType;

    private String idempotencyKey;

    /** 请求规范化哈希（SHA-256 小写 hex） */
    private String requestHash;

    private Long fulfillmentOrderId;

    private Long shipmentId;

    private ShipmentOperationStatus status;

    /** 处理结果快照（JSON） */
    private String responseSnapshot;

    private String errorCode;

    private String errorMessage;

    private LocalDateTime createdAt;

    private LocalDateTime completedAt;

    /**
     * 发起操作：初始 1 处理中。
     */
    public static ShipmentOperation start(Long id, Long tenantId, Long shopId,
                                          ShipmentOperationType operationType, String idempotencyKey,
                                          String requestHash, Long fulfillmentOrderId) {
        return ShipmentOperation.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .operationType(operationType)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .fulfillmentOrderId(fulfillmentOrderId)
                .status(ShipmentOperationStatus.PROCESSING)
                .createdAt(LocalDateTime.now())
                .build();
    }

    /**
     * 标记成功并绑定产生的包裹。
     */
    public void markSuccess(Long shipmentId, String responseSnapshot) {
        this.status = ShipmentOperationStatus.SUCCESS;
        this.shipmentId = shipmentId;
        this.responseSnapshot = responseSnapshot;
        this.completedAt = LocalDateTime.now();
    }
}
