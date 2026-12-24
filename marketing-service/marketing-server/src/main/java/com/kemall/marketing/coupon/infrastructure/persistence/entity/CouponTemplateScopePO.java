package com.kemall.marketing.coupon.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 优惠券适用范围持久化对象（coupon_template_scope）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("coupon_template_scope")
public class CouponTemplateScopePO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long templateId;

    /** 1全部商品 2商品 3分类 4品牌 */
    private Integer scopeType;

    /** 目标ID，全部商品时为0 */
    private Long targetId;

    /** 1包含 0排除 */
    private Integer includeFlag;
}
