package com.kemall.pay.payment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 退款执行尝试持久化对象（refund_attempt）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("refund_attempt")
public class RefundAttemptPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long refundId;

    private String refundNo;

    private Integer attemptNo;

    private String providerType;

    private String providerAccountRef;

    private String requestNo;

    private String providerTransactionNo;

    private Long amount;

    /** 0待执行 1处理中 2成功 3明确失败 4结果未知 */
    private Integer status;

    private LocalDateTime requestAt;

    private LocalDateTime finishedAt;

    private String errorCode;

    private String errorMessage;

    private String requestSnapshot;

    private String responseSnapshot;
}
