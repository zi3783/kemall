package com.kemall.cart.cartitem.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 购物车商品明细持久化对象（cart_item）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cart_item")
public class CartItemPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long cartId;

    private Long spuId;

    private Long skuId;

    private String productName;

    private String skuName;

    /** JSON 列，按字符串读写 */
    private String skuSpecJson;

    private String mainImage;

    private Integer quantity;

    /** 0 否，1 是 */
    private Integer selected;

    /** 1 有效，2 SPU 下架，3 SKU 禁用，4 商品不可售，5 待校验 */
    private Integer validStatus;

    private String invalidReason;

    private Long priceSnapshot;

    private String currency;

    private LocalDateTime priceSnapshotAt;

    @TableLogic
    private Integer deleted;
}
