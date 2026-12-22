package com.kemall.aftersale.aftersale.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 售后主单持久化对象（aftersale_order）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("aftersale_order")
public class AftersaleOrderPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private String aftersaleNo;

    private Long orderId;

    private String orderNo;

    private Long userId;

    private String currency;

    /** 1仅退款 2退货退款 */
    private Integer type;

    /** 10申请中 20审核通过 30审核拒绝 40等待退货 50退货运输中 60待验收 70验收不通过 80处理中 90退款中 110完成 120取消 */
    private Integer status;

    private String reasonCode;

    private String reasonDesc;

    private String rejectReason;

    private Long applyAmount;

    private Long approvedAmount;

    private Long refundingAmount;

    private Long refundedAmount;

    private Integer version;

    private LocalDateTime appliedAt;

    private LocalDateTime approvedAt;

    private LocalDateTime completedAt;

    private LocalDateTime cancelledAt;
}
