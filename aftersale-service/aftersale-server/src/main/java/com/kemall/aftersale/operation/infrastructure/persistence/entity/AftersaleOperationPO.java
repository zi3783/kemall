package com.kemall.aftersale.operation.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 售后命令幂等记录持久化对象（aftersale_operation）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("aftersale_operation")
public class AftersaleOperationPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private String operationType;

    private String idempotencyKey;

    private String requestHash;

    /** 1消费者 2商家员工 3平台管理员 4系统 */
    private Integer operatorType;

    private Long operatorId;

    /** 0处理中 1成功 2明确失败 */
    private Integer status;

    private String resultCode;

    private String resultMessage;

    private String resultPayload;

    private LocalDateTime completedAt;

    /** RETRY 认领租约截止时间（NULL 或已过期 = 可接管） */
    private LocalDateTime claimUntil;
}
