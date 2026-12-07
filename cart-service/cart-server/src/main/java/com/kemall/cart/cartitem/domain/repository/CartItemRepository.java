package com.kemall.cart.cartitem.domain.repository;

import com.kemall.cart.cartitem.domain.model.CartItem;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 购物车明细仓储端口。
 *
 * <p>多 id 写操作（softDeleteByIdsSorted / updateValidationResultSorted）
 * 入参必须已按 itemId 升序排序，Impl 内逐条 update 防死锁。</p>
 */
public interface CartItemRepository {

    /** 查询购物车内未删除的明细（已按 createdAt ASC / id ASC 排序）。 */
    List<CartItem> findActiveByCartId(long cartId);

    /** 按 SKU 在购物车内查找（可激活/软删复活用）。 */
    Optional<CartItem> findBySkuInCart(long cartId, long skuId);

    /** 按 SKU 在购物车内查找（含软删记录，复活场景用）。 */
    Optional<CartItem> findBySkuIncludeDeleted(long cartId, long skuId);

    /** 按 itemId + cartId 查找（verifyScope 用）。 */
    Optional<CartItem> findByIdAndCartId(long itemId, long cartId);

    /** 插入新明细，回填 generated id。 */
    void insert(CartItem item);

    /** 按购物车 ID 全量软删（CartAppService.clear() 用，内部已按 id 升序逐条）。 */
    void softDeleteByCartId(long cartId);

    /**
     * 更新 quantity / selected / 快照字段（非校验回写）。
     * 单条按 id 写，无需排序。
     */
    void updateBasic(CartItem item);

    /**
     * 批量逻辑删除，**入参须已按 itemId 升序**，Impl 逐条加锁。
     */
    void softDeleteByIdsSorted(List<Long> itemIds);

    /** 软删复活：恢复 deleted=0 + 合并 quantity。 */
    void reviveAndMergeQuantity(long itemId, int deltaQty);

    /**
     * 批量更新 valid_status / invalid_reason / price_snapshot / price_snapshot_at。
     * **入参须已按 itemId 升序**，Impl 逐条加锁。
     */
    void updateValidationResultSorted(List<CartItem> items, LocalDateTime snapshotAt);
}
