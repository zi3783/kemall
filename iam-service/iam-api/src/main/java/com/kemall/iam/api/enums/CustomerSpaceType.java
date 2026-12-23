package com.kemall.iam.api.enums;

/**
 * 消费者空间类型。
 * <p>
 * 消费者空间上下文是独立于租户/店铺/平台管理员工作空间的另一套协议，
 * 仅存在于 Redis，不进入 JWT claims。
 */
public enum CustomerSpaceType {

    /** 无空间上下文（未切换或已离开） */
    NONE,

    /** 店铺空间（tenantId + shopId） */
    SHOP
    ;
}
