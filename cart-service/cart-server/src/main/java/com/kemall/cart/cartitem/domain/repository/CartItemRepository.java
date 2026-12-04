package com.kemall.cart.cartitem.domain.repository;

import com.kemall.cart.cartitem.domain.model.CartItem;

import java.util.List;

/**
 * 购物车明细仓储端口。
 *
 * <p>M3 仅提供读取与清空；加购、改数量、勾选、软删复活在 cartItem 子域后续迭代补充。</p>
 */
public interface CartItemRepository {

    /** 查询购物车内未删除的明细。 */
    List<CartItem> findActiveByCartId(long cartId);

    /** 逻辑删除购物车内全部明细（购物车清空）。 */
    void softDeleteByCartId(long cartId);
}
