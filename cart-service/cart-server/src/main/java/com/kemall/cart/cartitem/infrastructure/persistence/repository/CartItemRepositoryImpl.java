package com.kemall.cart.cartitem.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.cart.cartitem.domain.model.CartItem;
import com.kemall.cart.cartitem.domain.repository.CartItemRepository;
import com.kemall.cart.cartitem.infrastructure.persistence.entity.CartItemPO;
import com.kemall.cart.cartitem.infrastructure.persistence.mapper.CartItemMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 购物车明细仓储实现。
 *
 * <p>所有涉及多条 item 的写操作（softDeleteByIdsSorted / updateValidationResultSorted）
 * 入参须已按 itemId 升序，逐条 UPDATE 保证锁顺序，防止多事务并发时出现 ABBA 死锁。</p>
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class CartItemRepositoryImpl implements CartItemRepository {

    private final CartItemMapper cartItemMapper;

    // ===== 查询 =====

    @Override
    public List<CartItem> findActiveByCartId(long cartId) {
        return cartItemMapper.selectList(Wrappers.<CartItemPO>lambdaQuery()
                        .eq(CartItemPO::getCartId, cartId)
                        .orderByAsc(CartItemPO::getCreatedAt)
                        .orderByAsc(CartItemPO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<CartItem> findBySkuInCart(long cartId, long skuId) {
        return Optional.ofNullable(cartItemMapper.selectOne(Wrappers.<CartItemPO>lambdaQuery()
                        .eq(CartItemPO::getCartId, cartId)
                        .eq(CartItemPO::getSkuId, skuId)
                        .last("LIMIT 1")))
                .map(this::toDomain);
    }

    @Override
    public Optional<CartItem> findBySkuIncludeDeleted(long cartId, long skuId) {
        return Optional.ofNullable(cartItemMapper.selectBySkuIncludeDeleted(cartId, skuId))
                .map(this::toDomain);
    }

    @Override
    public Optional<CartItem> findByIdAndCartId(long itemId, long cartId) {
        return Optional.ofNullable(cartItemMapper.selectOne(Wrappers.<CartItemPO>lambdaQuery()
                        .eq(CartItemPO::getId, itemId)
                        .eq(CartItemPO::getCartId, cartId)))
                .map(this::toDomain);
    }

    // ===== 写操作 =====

    @Override
    public void insert(CartItem item) {
        CartItemPO po = toPO(item);
        if (po.getId() == null) {
            po.setId(IdWorker.getId());
        }
        cartItemMapper.insert(po);
        item.setId(po.getId());
    }

    @Override
    public void updateBasic(CartItem item) {
        cartItemMapper.update(null, Wrappers.<CartItemPO>lambdaUpdate()
                .eq(CartItemPO::getId, item.getId())
                .set(item.getQuantity() != null, CartItemPO::getQuantity, item.getQuantity())
                .set(item.getSelected() != null, CartItemPO::getSelected,
                        Boolean.TRUE.equals(item.getSelected()) ? 1 : 0)
                .set(item.getProductName() != null, CartItemPO::getProductName, item.getProductName())
                .set(item.getSkuName() != null, CartItemPO::getSkuName, item.getSkuName())
                .set(item.getSkuSpecJson() != null, CartItemPO::getSkuSpecJson, item.getSkuSpecJson())
                .set(item.getMainImage() != null, CartItemPO::getMainImage, item.getMainImage())
                .set(CartItemPO::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public void softDeleteByCartId(long cartId) {
        // 按 id 升序先查出来，再逐条 delete，防死锁
        List<Long> ids = cartItemMapper.selectList(Wrappers.<CartItemPO>lambdaQuery()
                        .eq(CartItemPO::getCartId, cartId)
                        .orderByAsc(CartItemPO::getId))
                .stream().map(CartItemPO::getId).toList();
        for (Long id : ids) {
            cartItemMapper.deleteById(id);
        }
    }

    @Override
    public void softDeleteByIdsSorted(List<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return;
        }
        assertSortedAsc(itemIds);
        for (Long id : itemIds) {
            cartItemMapper.deleteById(id);   // @TableLogic → UPDATE SET deleted=1 WHERE id=?
        }
    }

    @Override
    public void reviveAndMergeQuantity(long itemId, int deltaQty) {
        LocalDateTime now = LocalDateTime.now();
        cartItemMapper.update(null, Wrappers.<CartItemPO>lambdaUpdate()
                // 复活：把 deleted 置 0（绕过 @TableLogic 的自动加 deleted=0 条件）
                .eq(CartItemPO::getId, itemId)
                .setSql("deleted = 0")
                .setSql("quantity = quantity + " + deltaQty)
                .set(CartItemPO::getUpdatedAt, now));
    }

    @Override
    public void updateValidationResultSorted(List<CartItem> items, LocalDateTime snapshotAt) {
        if (items == null || items.isEmpty()) {
            return;
        }
        assertSortedAsc(items.stream().map(CartItem::getId).toList());
        LocalDateTime now = LocalDateTime.now();
        for (CartItem item : items) {
            cartItemMapper.update(null, Wrappers.<CartItemPO>lambdaUpdate()
                    .eq(CartItemPO::getId, item.getId())
                    .set(CartItemPO::getValidStatus, item.getValidStatus())
                    .set(CartItemPO::getInvalidReason, item.getInvalidReason())
                    .set(CartItemPO::getPriceSnapshot, item.getPriceSnapshot())
                    .set(CartItemPO::getPriceSnapshotAt, snapshotAt)
                    .set(CartItemPO::getUpdatedAt, now));
        }
    }

    // ===== 辅助 =====

    /** 断言 id 列表已升序，防多事务并发时锁顺序不同导致死锁。 */
    private void assertSortedAsc(List<Long> ids) {
        for (int i = 1; i < ids.size(); i++) {
            if (ids.get(i - 1) > ids.get(i)) {
                throw new IllegalStateException("itemIds must be sorted ascending for deadlock prevention");
            }
        }
    }

    private CartItemPO toPO(CartItem item) {
        CartItemPO po = new CartItemPO();
        po.setId(item.getId());
        po.setTenantId(item.getTenantId());
        po.setShopId(item.getShopId());
        po.setCartId(item.getCartId());
        po.setSpuId(item.getSpuId());
        po.setSkuId(item.getSkuId());
        po.setProductName(item.getProductName());
        po.setSkuName(item.getSkuName());
        po.setSkuSpecJson(item.getSkuSpecJson());
        po.setMainImage(item.getMainImage());
        po.setQuantity(item.getQuantity());
        po.setSelected(Boolean.TRUE.equals(item.getSelected()) ? 1 : 0);
        po.setValidStatus(item.getValidStatus());
        po.setInvalidReason(item.getInvalidReason());
        po.setPriceSnapshot(item.getPriceSnapshot());
        po.setCurrency(item.getCurrency());
        po.setPriceSnapshotAt(item.getPriceSnapshotAt());
        return po;
    }

    private CartItem toDomain(CartItemPO po) {
        return CartItem.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .cartId(po.getCartId())
                .spuId(po.getSpuId())
                .skuId(po.getSkuId())
                .productName(po.getProductName())
                .skuName(po.getSkuName())
                .skuSpecJson(po.getSkuSpecJson())
                .mainImage(po.getMainImage())
                .quantity(po.getQuantity())
                .selected(Integer.valueOf(1).equals(po.getSelected()))
                .validStatus(po.getValidStatus())
                .invalidReason(po.getInvalidReason())
                .priceSnapshot(po.getPriceSnapshot())
                .currency(po.getCurrency())
                .priceSnapshotAt(po.getPriceSnapshotAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
