package com.kemall.aftersale.operation.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 售后命令幂等记录（aftersale_operation）。
 *
 * <p>同键（tenant + operation_type + idempotency_key）唯一；request_hash 为请求
 * SHA-256 摘要，同键同参重放返回首次结果（result_payload JSON），异参拒绝。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleOperation {

    /** 操作类型：售后申请 */
    public static final String TYPE_APPLY = "APPLY";

    /** 操作类型：售后取消 */
    public static final String TYPE_CANCEL = "CANCEL";

    /** 操作类型：审核 */
    public static final String TYPE_AUDIT = "AUDIT";

    /** 操作类型：创建退货包裹 */
    public static final String TYPE_CREATE_RETURN = "CREATE_RETURN";

    /** 操作类型：填写退货物流 */
    public static final String TYPE_DISPATCH_RETURN = "DISPATCH_RETURN";

    /** 操作类型：验收登记 */
    public static final String TYPE_INSPECT = "INSPECT";

    /** 操作类型：发起退款编排 */
    public static final String TYPE_START_REFUND = "START_REFUND";

    /** 操作类型：验收入库 */
    public static final String TYPE_INBOUND = "INBOUND";

    /** 状态：处理中 */
    public static final int STATUS_PROCESSING = 0;

    /** 状态：成功 */
    public static final int STATUS_SUCCESS = 1;

    /** 状态：明确失败 */
    public static final int STATUS_FAILED = 2;

    private Long id;

    private Long tenantId;

    private Long shopId;

    /** 申请创建前可为空 */
    private Long aftersaleId;

    private String operationType;

    private String idempotencyKey;

    /** 请求内容 SHA-256 摘要 */
    private String requestHash;

    private OperatorType operatorType;

    private Long operatorId;

    private Integer status;

    private String resultCode;

    private String resultMessage;

    /** 成功结果快照（JSON 字符串） */
    private String resultPayload;

    private LocalDateTime createdAt;

    private LocalDateTime completedAt;

    /** RETRY 认领租约截止时间（NULL 或已过期 = 可接管；防并发双 RETRY） */
    private LocalDateTime claimUntil;

    /**
     * 新建处理中记录。
     */
    public static AftersaleOperation processing(Long id, Long tenantId, Long shopId, Long aftersaleId,
                                                String operationType, String idempotencyKey,
                                                String requestHash, OperatorType operatorType,
                                                Long operatorId) {
        return AftersaleOperation.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .aftersaleId(aftersaleId)
                .operationType(operationType)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .operatorType(operatorType)
                .operatorId(operatorId)
                .status(STATUS_PROCESSING)
                .build();
    }

    /**
     * 是否处理中。
     */
    public boolean isProcessing() {
        return this.status != null && this.status == STATUS_PROCESSING;
    }

    /**
     * 是否成功。
     */
    public boolean isSuccess() {
        return this.status != null && this.status == STATUS_SUCCESS;
    }

    /**
     * 结果上下文（异常 context 用）。
     */
    public Map<String, Object> conflictContext() {
        return Map.of("idempotencyKey", String.valueOf(idempotencyKey),
                "operationType", String.valueOf(operationType));
    }
}
