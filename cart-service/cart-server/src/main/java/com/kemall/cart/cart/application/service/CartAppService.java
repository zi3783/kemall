package com.kemall.cart.cart.application.service;

import com.kemall.cart.api.dto.cart.CartInfo;
import com.kemall.cart.api.dto.cart.CreateCartRequest;
import com.kemall.cart.api.dto.cart.UpdateCartStatusRequest;
import com.kemall.cart.cart.application.support.CartNoGenerator;
import com.kemall.cart.cart.domain.exception.CartBusinessException;
import com.kemall.cart.cart.domain.exception.CartErrorCode;
import com.kemall.cart.cart.domain.model.Cart;
import com.kemall.cart.cart.domain.model.CartScope;
import com.kemall.cart.cart.domain.repository.CartRepository;
import com.kemall.cart.cartitem.domain.model.CartItem;
import com.kemall.cart.cartitem.domain.repository.CartItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 购物车应用服务：按需创建、查询、状态管理、清空。
 */
@Service
@RequiredArgsConstructor
public class CartAppService {

    private final CartRepository cartRepository;

    private final CartItemRepository cartItemRepository;

    private final CartNoGenerator cartNoGenerator;

    /**
     * 按需创建或获取购物车；同一作用域重复调用返回同一辆购物车。
     */
    @Transactional(rollbackFor = Exception.class)
    public CartInfo getOrCreate(long userId, CreateCartRequest request) {
        CartScope scope = CartScope.of(userId, request.getTenantId(), request.getShopId(), request.getCurrency());
        Cart cart = cartRepository.findOrCreate(Cart.create(scope, cartNoGenerator.next()));
        return toInfo(cart);
    }

    /**
     * 查询当前购物车；未创建时返回空视图。
     */
    @Transactional(readOnly = true)
    public CartInfo current(long userId, Long tenantId, Long shopId, String currency) {
        CartScope scope = CartScope.of(userId, tenantId, shopId, currency);
        return cartRepository.find(scope).map(this::toInfo).orElseGet(() -> emptyInfo(scope));
    }

    /**
     * 购物车状态管理（1 正常 / 2 停用），带乐观锁。
     */
    @Transactional(rollbackFor = Exception.class)
    public CartInfo changeStatus(long userId, UpdateCartStatusRequest request) {
        CartScope scope = CartScope.of(userId, request.getTenantId(), request.getShopId(), request.getCurrency());
        Cart cart = cartRepository.find(scope)
                .orElseThrow(() -> new CartBusinessException(CartErrorCode.CART_NOT_FOUND));
        cart.changeStatus(request.getStatus());
        cartRepository.update(cart);
        return toInfo(cart);
    }

    /**
     * 清空购物车：逻辑删除全部明细并递增购物车版本；购物车不存在时幂等返回。
     */
    @Transactional(rollbackFor = Exception.class)
    public void clear(long userId, Long tenantId, Long shopId, String currency) {
        CartScope scope = CartScope.of(userId, tenantId, shopId, currency);
        Optional<Cart> cartOptional = cartRepository.find(scope);
        if (cartOptional.isEmpty()) {
            return;
        }
        Cart cart = cartOptional.get();
        cartItemRepository.softDeleteByCartId(cart.getId());
        cartRepository.update(cart);
    }

    private CartInfo toInfo(Cart cart) {
        List<CartItem> items = cartItemRepository.findActiveByCartId(cart.getId());
        int totalQuantity = items.stream()
                .mapToInt(item -> item.getQuantity() == null ? 0 : item.getQuantity())
                .sum();
        int selectedCount = 0;
        int selectedQuantity = 0;
        for (CartItem item : items) {
            if (Boolean.TRUE.equals(item.getSelected())) {
                selectedCount++;
                selectedQuantity += item.getQuantity() == null ? 0 : item.getQuantity();
            }
        }
        return CartInfo.builder()
                .cartId(cart.getId())
                .cartNo(cart.getCartNo())
                .tenantId(cart.getTenantId())
                .shopId(cart.getShopId())
                .currency(cart.getCurrency())
                .status(cart.getStatus())
                .itemCount(items.size())
                .totalQuantity(totalQuantity)
                .selectedCount(selectedCount)
                .selectedQuantity(selectedQuantity)
                .version(cart.getVersion())
                .createdAt(cart.getCreatedAt())
                .updatedAt(cart.getUpdatedAt())
                .build();
    }

    private CartInfo emptyInfo(CartScope scope) {
        return CartInfo.builder()
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .currency(scope.currency())
                .itemCount(0)
                .totalQuantity(0)
                .selectedCount(0)
                .selectedQuantity(0)
                .build();
    }
}
