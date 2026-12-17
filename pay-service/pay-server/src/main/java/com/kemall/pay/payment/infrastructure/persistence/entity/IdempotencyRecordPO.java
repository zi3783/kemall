package com.kemall.pay.payment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 接口幂等记录持久化对象（idempotency_record）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("idempotency_record")
public class IdempotencyRecordPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private String operation;

    private String idempotencyKey;

    private String requestHash;

    private String resourceType;

    private String resourceNo;

    /** 0处理中 1成功 2最终失败 */
    private Integer status;

    private String responseJson;

    private LocalDateTime expireAt;
}
