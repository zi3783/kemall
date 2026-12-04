package com.kemall.cart.cartitem.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.cart.cartitem.domain.model.CartItem;
import com.kemall.cart.cartitem.domain.repository.CartItemRepository;
import com.kemall.cart.cartitem.infrastructure.persistence.entity.CartItemPO;
import com.kemall.cart.cartitem.infrastructure.persistence.mapper.CartItemMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 购物车明细仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class CartItemRepositoryImpl implements CartItemRepository {

    private final CartItemMapper cartItemMapper;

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
    public void softDeleteByCartId(long cartId) {
        cartItemMapper.delete(Wrappers.<CartItemPO>lambdaQuery()
                .eq(CartItemPO::getCartId, cartId));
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
