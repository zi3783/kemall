package com.kemall.cart.api.dto.cart;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 购物车主表信息与明细统计。
 *
 * <p>M3 只返回主表与统计信息；明细列表由 cartQuery 子域提供。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartInfo {

    /** 购物车 ID；未创建时为 null */
    private Long cartId;

    /** 购物车业务编号 */
    private String cartNo;

    private Long tenantId;

    private Long shopId;

    private String currency;

    /** 1 正常，2 停用 */
    private Integer status;

    /** 商品种类数 */
    private Integer itemCount;

    /** 商品总数量 */
    private Integer totalQuantity;

    /** 选中商品种类数 */
    private Integer selectedCount;

    /** 选中商品总数量 */
    private Integer selectedQuantity;

    /** 乐观锁版本 */
    private Long version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
