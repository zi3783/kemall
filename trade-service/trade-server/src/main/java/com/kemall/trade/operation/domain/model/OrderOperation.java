package com.kemall.trace.operation.domain.model;

import com.kemall.trace.operation.domain.exception.OperationBusinessException;
import com.kemall.trace.operation.domain.exception.OperationErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 订单业务操作及幂等记录聚合根（order_operation）。
 *
 * <p>一次业务动作（创建订单/取消订单/确认收货/创建订单组/取消订单组等）对应一条
 * 操作记录：幂等键 {@code (tenant_id, operation_type, idempotency_key)} 全局唯一
 * （数据库唯一键兜底），{@code requestHash} 绑定请求内容防同键异参重放。</p>
 *
 * <p>作用域约束（DDL chk_operation_scope）：店铺级操作（1-4）必须关联子订单且
 * shop_id &gt; 0；组级操作（5-6）必须关联订单组且 shop_id = 0。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderOperation {

    private Long id;

    private Long tenantId;

    private Long shopId;

    /** 店铺级操作关联的子订单 ID（组级操作为 null） */
    private Long orderId;

    /** 组级操作关联的订单组 ID（店铺级操作为 null） */
    private Long orderGroupId;

    private String operationNo;

    private OrderOperationType operationType;

    private OperationStatus operationStatus;

    private OperationTriggerType triggerType;

    /** 幂等键（建议 = 业务单号 + 动作，租户内唯一） */
    private String idempotencyKey;

    /** 请求规范化哈希（SHA-256 小写 hex，64 位） */
    private String requestHash;

    /** 父操作 ID（如组取消派生的子订单取消） */
    private Long parentOperationId;

    /** 操作人类型（字典同 CancelTriggerSource） */
    private Integer operatorType;

    private Long operatorId;

    private String resultCode;

    private String resultMessage;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 发起操作：初始 0 处理中。
     *
     * @throws OperationBusinessException 操作类型与作用域不匹配（45046）
     */
    public static OrderOperation start(Long id, Long tenantId, Long shopId,
                                       Long orderId, Long orderGroupId,
                                       String operationNo, OrderOperationType operationType,
                                       OperationTriggerType triggerType,
                                       String idempotencyKey, String requestHash,
                                       Long parentOperationId,
                                       Integer operatorType, Long operatorId) {
        validateScope(operationType, shopId, orderId, orderGroupId);
        return OrderOperation.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .orderId(orderId)
                .orderGroupId(orderGroupId)
                .operationNo(operationNo)
                .operationType(operationType)
                .operationStatus(OperationStatus.PROCESSING)
                .triggerType(triggerType)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .parentOperationId(parentOperationId)
                .operatorType(operatorType)
                .operatorId(operatorId)
                .startedAt(LocalDateTime.now())
                .build();
    }

    /**
     * 标记成功（可从处理中/可重试失败迁入）。
     */
    public void markSuccess(String resultCode, String resultMessage) {
        assertMovableToOutcome();
        this.operationStatus = OperationStatus.SUCCESS;
        this.resultCode = resultCode;
        this.resultMessage = resultMessage;
        this.completedAt = LocalDateTime.now();
    }

    /**
     * 标记业务拒绝（可从处理中/可重试失败迁入）。
     */
    public void markRejected(String resultCode, String resultMessage) {
        assertMovableToOutcome();
        this.operationStatus = OperationStatus.BUSINESS_REJECTED;
        this.resultCode = resultCode;
        this.resultMessage = resultMessage;
        this.completedAt = LocalDateTime.now();
    }

    /**
     * 标记可重试失败（仅从处理中迁入）。
     */
    public void markRetryableFailure(String resultCode, String resultMessage) {
        if (this.operationStatus != OperationStatus.PROCESSING) {
            throw invalidStatus();
        }
        this.operationStatus = OperationStatus.RETRYABLE_FAILURE;
        this.resultCode = resultCode;
        this.resultMessage = resultMessage;
        this.completedAt = LocalDateTime.now();
    }

    /**
     * 标记需人工处理（可从处理中/可重试失败迁入）。
     */
    public void markManualRequired(String resultCode, String resultMessage) {
        assertMovableToOutcome();
        this.operationStatus = OperationStatus.MANUAL_REQUIRED;
        this.resultCode = resultCode;
        this.resultMessage = resultMessage;
        this.completedAt = LocalDateTime.now();
    }

    /**
     * 重试重启：3 可重试失败 → 0 处理中。
     */
    public void restartForRetry() {
        if (this.operationStatus != OperationStatus.RETRYABLE_FAILURE) {
            throw invalidStatus();
        }
        this.operationStatus = OperationStatus.PROCESSING;
        this.completedAt = null;
    }

    private void assertMovableToOutcome() {
        if (this.operationStatus != OperationStatus.PROCESSING
                && this.operationStatus != OperationStatus.RETRYABLE_FAILURE) {
            throw invalidStatus();
        }
    }

    private OperationBusinessException invalidStatus() {
        return new OperationBusinessException(OperationErrorCode.OPERATION_STATUS_INVALID,
                Map.of("operationNo", String.valueOf(operationNo),
                        "status", String.valueOf(operationStatus)));
    }

    /**
     * 作用域校验：与 DDL chk_operation_scope 一致。
     */
    private static void validateScope(OrderOperationType type, Long shopId,
                                      Long orderId, Long orderGroupId) {
        boolean shopLevelValid = type.isShopLevel()
                && shopId != null && shopId > 0
                && orderId != null && orderGroupId == null;
        boolean groupLevelValid = type.isGroupLevel()
                && (shopId == null || shopId == 0)
                && orderGroupId != null && orderId == null;
        if (!shopLevelValid && !groupLevelValid) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_STATUS_INVALID,
                    Map.of("operationType", String.valueOf(type),
                            "shopId", String.valueOf(shopId),
                            "orderId", String.valueOf(orderId),
                            "orderGroupId", String.valueOf(orderGroupId)));
        }
    }
}
