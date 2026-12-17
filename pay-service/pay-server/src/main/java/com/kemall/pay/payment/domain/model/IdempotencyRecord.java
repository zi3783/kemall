package com.kemall.pay.payment.domain.model;

import java.time.LocalDateTime;

/**
 * 接口幂等记录（pay_db.idempotency_record）。
 *
 * <p>唯一键 (tenant_id, operation, idempotency_key)：同一幂等身份重复调用时，
 * 后到者通过唯一键阻塞并在前一事务提交后读到最终状态：
 * 成功则重放 response_json，处理中则提示稍后重试，哈希不一致则拒绝。</p>
 */
public class IdempotencyRecord {

    private Long id;

    private Long tenantId;

    /** 操作类型，见 {@link PayOperation} */
    private String operation;

    private String idempotencyKey;

    /** 规范化请求体 SHA-256 */
    private String requestHash;

    private String resourceType;

    private String resourceNo;

    private IdempotencyStatus status;

    /** 可重放的响应内容（JSON） */
    private String responseJson;

    private LocalDateTime expireAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public static IdempotencyRecord start(Long id, Long tenantId, String operation,
                                          String idempotencyKey, String requestHash) {
        IdempotencyRecord record = new IdempotencyRecord();
        record.id = id;
        record.tenantId = tenantId;
        record.operation = operation;
        record.idempotencyKey = idempotencyKey;
        record.requestHash = requestHash;
        record.status = IdempotencyStatus.PROCESSING;
        return record;
    }

    /**
     * 持久化重建。
     */
    public static IdempotencyRecord restore(Long id, Long tenantId, String operation, String idempotencyKey,
                                            String requestHash, String resourceType, String resourceNo,
                                            Integer status, String responseJson) {
        IdempotencyRecord record = new IdempotencyRecord();
        record.id = id;
        record.tenantId = tenantId;
        record.operation = operation;
        record.idempotencyKey = idempotencyKey;
        record.requestHash = requestHash;
        record.resourceType = resourceType;
        record.resourceNo = resourceNo;
        record.status = IdempotencyStatus.fromCode(status);
        record.responseJson = responseJson;
        return record;
    }

    /**
     * 标记成功并保存可重放响应。
     */
    public void markSuccess(String responseJson, String resourceType, String resourceNo) {
        this.status = IdempotencyStatus.SUCCESS;
        this.responseJson = responseJson;
        this.resourceType = resourceType;
        this.resourceNo = resourceNo;
    }

    /**
     * 标记最终失败（保留拒绝原因供重放）。
     */
    public void markFailed(String responseJson, String resourceNo) {
        this.status = IdempotencyStatus.FINAL_FAILURE;
        this.responseJson = responseJson;
        this.resourceNo = resourceNo;
    }

    public boolean isSameRequest(String hash) {
        return requestHash != null && requestHash.equals(hash);
    }

    public boolean isSuccess() {
        return status == IdempotencyStatus.SUCCESS;
    }

    public Long getId() {
        return id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public String getOperation() {
        return operation;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public String getResourceType() {
        return resourceType;
    }

    public String getResourceNo() {
        return resourceNo;
    }

    public IdempotencyStatus getStatus() {
        return status;
    }

    public String getResponseJson() {
        return responseJson;
    }

    public LocalDateTime getExpireAt() {
        return expireAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
