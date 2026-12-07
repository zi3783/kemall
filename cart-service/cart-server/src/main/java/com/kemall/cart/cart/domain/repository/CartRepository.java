package com.kemall.cart.cart.domain.repository;

import com.kemall.cart.cart.domain.model.Cart;
import com.kemall.cart.cart.domain.model.CartScope;

import java.util.Optional;

/**
 * 购物车聚合根仓储端口。
 *
 * <p>所有查询强制带 tenantId + shopId + userId + currency，不提供仅按主键的查询。</p>
 */
public interface CartRepository {

    /** 按作用域查询购物车。 */
    Optional<Cart> find(CartScope scope);

    /**
     * 按作用域获取购物车，不存在则插入 candidate。
     *
     * <p>并发创建由唯一键兜底：插入冲突时回查已存在记录。</p>
     */
    Cart findOrCreate(Cart candidate);

    /** 更新购物车状态/版本，按 version 做乐观锁。 */
    void update(Cart cart);

    /**
     * 仅递增购物车版本号（供 CartValidation 等子域在明细回写后 bump）。
     *
     * @return 受影响行数；0 表示购物车不存在或乐观锁冲突
     */
    int incrementVersion(long cartId);
}
