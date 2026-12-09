package com.kemall.inventory.stock.operation.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 库存操作幂等记录实体。
 *
 * <p>V1 仅持久化成功操作（status=2）；同 {@code (tenant, shop, idempotencyKey)} 唯一。
 * {@code requestHash} 为规范化请求的 SHA-256，用于区分"同键重放"与"同键冲突"。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockOperation {

    private Long id;

    private Long tenantId;

    /** 发起操作的店铺（>0） */
    private Long shopId;

    private String operationNo;

    private String idempotencyKey;

    private OperationType operationType;

    private String bizType;

    private String bizNo;

    /** 规范化请求的 SHA-256（64 位小写 hex） */
    private String requestHash;

    /** 操作状态：2=成功 */
    private Integer status;

    /** 成功结果快照（JSON） */
    private String resultJson;

    private LocalDateTime createdAt;

    private LocalDateTime completedAt;

    public static final int STATUS_SUCCESS = 2;
}
