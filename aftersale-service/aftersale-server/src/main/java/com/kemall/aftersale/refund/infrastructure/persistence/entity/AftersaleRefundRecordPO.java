package com.kemall.aftersale.refund.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 售后退款关联持久化对象（aftersale_refund_record）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("aftersale_refund_record")
public class AftersaleRefundRecordPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Long tradeRefundOrderId;

    private String refundNo;

    private Long refundAmount;

    private String currency;

    /** 0申请中 1审核通过 2退款处理中 3成功 4失败 5关闭 */
    private Integer status;

    private String failureReason;

    private LocalDateTime completedAt;
}
