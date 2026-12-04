package com.kemall.cart.cart.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 购物车持久化对象（cart）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cart")
public class CartPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private String cartNo;

    private Long tenantId;

    private Long shopId;

    private Long userId;

    private String currency;

    /** 1 正常，2 停用 */
    private Integer status;

    /** 乐观锁版本 */
    private Long version;
}
