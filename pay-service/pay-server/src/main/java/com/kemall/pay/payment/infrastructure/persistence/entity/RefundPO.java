package com.kemall.pay.payment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 退款单持久化对象（refund）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("refund")
public class RefundPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private String refundNo;

    private Long tradeRefundOrderId;

    private String tradeRefundNo;

    private Long paymentId;

    private String paymentNo;

    private String currency;

    private Long refundAmount;

    /** 0待退款 1处理中 2退款成功 3明确失败 4已关闭 5结果未知 */
    private Integer status;

    private LocalDateTime successAt;

    private String remark;

    @Version
    private Integer version;
}
