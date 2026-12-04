package com.kemall.cart.cart.domain.model;

import com.kemall.cart.cart.domain.exception.CartBusinessException;
import com.kemall.cart.cart.domain.exception.CartErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 购物车聚合根（cart）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Cart {

    /** 正常 */
    public static final int STATUS_ACTIVE = 1;

    /** 停用 */
    public static final int STATUS_DISABLED = 2;

    private Long id;

    /** 购物车业务编号 */
    private String cartNo;

    private Long tenantId;

    private Long shopId;

    /** 消费者全局用户 ID */
    private Long userId;

    private String currency;

    private Integer status;

    /** 乐观锁版本 */
    private Long version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public static Cart create(CartScope scope, String cartNo) {
        return Cart.builder()
                .cartNo(cartNo)
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .userId(scope.userId())
                .currency(scope.currency())
                .status(STATUS_ACTIVE)
                .version(0L)
                .build();
    }

    public CartScope scope() {
        return new CartScope(userId, tenantId, shopId, currency);
    }

    /**
     * 状态管理：仅允许 1 正常 / 2 停用。
     */
    public void changeStatus(Integer target) {
        if (target == null || (target != STATUS_ACTIVE && target != STATUS_DISABLED)) {
            throw new CartBusinessException(CartErrorCode.CART_STATUS_INVALID);
        }
        this.status = target;
    }

    public boolean isActive() {
        return Integer.valueOf(STATUS_ACTIVE).equals(status);
    }
}
