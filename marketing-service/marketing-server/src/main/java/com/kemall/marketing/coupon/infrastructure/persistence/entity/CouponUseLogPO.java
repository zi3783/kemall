package com.kemall.marketing.coupon.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 优惠券操作审计日志持久化对象（coupon_use_log）。表无 updated_at 列，不继承 BasePO。
 */
@Data
@TableName("coupon_use_log")
public class CouponUseLogPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long couponId;

    private Long operationId;

    private String orderNo;

    /** 1锁定 2核销 3释放 4撤销 5过期 */
    private Integer actionType;

    private Integer beforeStatus;

    private Integer afterStatus;

    /** 1用户 2商家 3系统 4平台管理员 */
    private Integer operatorType;

    private Long operatorId;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
