package com.kemall.pay.payment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 支付单持久化对象（payment）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("payment")
public class PaymentPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private String paymentNo;

    private Long orderId;

    private String orderNo;

    private String paymentMethod;

    private String currency;

    private Long amount;

    private Long paidAmount;

    private Long refundingAmount;

    private Long refundedAmount;

    /** 0待支付 1处理中 2支付成功 3支付失败 4已关闭 5部分退款 6全额退款 */
    private Integer status;

    private LocalDateTime paidAt;

    private LocalDateTime closedAt;

    private String remark;

    @Version
    private Integer version;
}
