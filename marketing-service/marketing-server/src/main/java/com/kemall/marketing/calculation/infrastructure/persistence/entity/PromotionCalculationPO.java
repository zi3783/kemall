package com.kemall.marketing.calculation.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 营销优惠计算快照持久化对象（promotion_calculation）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("promotion_calculation")
public class PromotionCalculationPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private String orderGroupNo;

    private String calculationNo;

    /** 0试算 1已锁定 2已确认 3已失效 */
    private Integer calculationStatus;

    private Long originalAmount;

    private Long promotionDiscount;

    private Long couponDiscount;

    private Long totalDiscount;

    private Long payableAmount;

    private String calculationSnapshot;

    private LocalDateTime expiredAt;

    private LocalDateTime confirmedAt;
}
