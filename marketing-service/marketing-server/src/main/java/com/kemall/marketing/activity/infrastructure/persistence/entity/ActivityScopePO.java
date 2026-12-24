package com.kemall.marketing.activity.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 活动规则适用范围持久化对象（activity_scope）。
 *
 * <p>ALL_PRODUCTS(1)：target_id=0, include_flag=1；
 * 商品(2)/分类(3)/品牌(4)：target_id>0。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("activity_scope")
public class ActivityScopePO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long activityId;

    private Integer ruleVersion;

    private Long ruleId;

    /** 1全部商品 2商品 3分类 4品牌 */
    private Integer scopeType;

    private Long targetId;

    /** 1包含 0排除 */
    private Integer includeFlag;
}
