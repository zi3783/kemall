package com.kemall.account.account.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 资金命令幂等记录（account_operation）。
 *
 * <p>唯一键（tenant, shop, account, operation_type, idempotency_key）：
 * 同键同 {@code request_hash} 重放首次结果（result_payload），异参拒绝（53022）；
 * 处理中占位先于外部调用独立提交，崩溃遗留可由下一请求接管。
 * 状态迁移：0 处理中 → 1 成功 / 2 失败，已出结论不得回退为处理中。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountOperation {

    private Long id;

    private long tenantId;

    private long shopId;

    private long accountId;

    private TransactionType operationType;

    private String idempotencyKey;

    /** 请求参数 SHA-256（大写十六进制 64 位） */
    private String requestHash;

    private OperationStatus status;

    private Long transactionId;

    private String resultCode;

    private String resultMessage;

    /** 首个成功结果快照（JSON 字符串），用于同键重放 */
    private String resultPayload;

    private LocalDateTime createdAt;

    private LocalDateTime completedAt;

    /**
     * 新建处理中占位（未出结论，completed_at 必须为空）。
     */
    public static AccountOperation processing(Long id, long tenantId, long shopId, long accountId,
                                              TransactionType operationType, String idempotencyKey,
                                              String requestHash, LocalDateTime now) {
        return AccountOperation.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .accountId(accountId)
                .operationType(operationType)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .status(OperationStatus.PROCESSING)
                .createdAt(now)
                .build();
    }

    public boolean isSuccess() {
        return status != null && status.isSuccess();
    }

    public boolean isProcessing() {
        return status != null && status.isProcessing();
    }

    /**
     * 标记成功（幂等重试最终成功允许从失败/处理中转为成功）。
     */
    public void markSuccess(String resultCode, String resultMessage, String resultPayload,
                            Long transactionId, LocalDateTime now) {
        this.status = OperationStatus.SUCCESS;
        this.resultCode = resultCode;
        this.resultMessage = resultMessage;
        this.resultPayload = resultPayload;
        this.transactionId = transactionId;
        this.completedAt = now;
    }

    /**
     * 标记明确失败（不覆盖已成功结论由仓储条件更新保证）。
     */
    public void markFailed(String resultCode, String resultMessage, LocalDateTime now) {
        this.status = OperationStatus.FAILED;
        this.resultCode = resultCode;
        this.resultMessage = resultMessage;
        this.completedAt = now;
    }
}
