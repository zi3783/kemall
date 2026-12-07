package com.kemall.cart.cart.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.cart.cart.domain.exception.CartBusinessException;
import com.kemall.cart.cart.domain.exception.CartErrorCode;
import com.kemall.cart.cart.domain.model.Cart;
import com.kemall.cart.cart.domain.model.CartScope;
import com.kemall.cart.cart.domain.repository.CartRepository;
import com.kemall.cart.cart.infrastructure.persistence.entity.CartPO;
import com.kemall.cart.cart.infrastructure.persistence.mapper.CartMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * 购物车聚合根仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class CartRepositoryImpl implements CartRepository {

    private final CartMapper cartMapper;

    @Override
    public Optional<Cart> find(CartScope scope) {
        CartPO po = cartMapper.selectOne(Wrappers.<CartPO>lambdaQuery()
                .eq(CartPO::getTenantId, scope.tenantId())
                .eq(CartPO::getShopId, scope.shopId())
                .eq(CartPO::getUserId, scope.userId())
                .eq(CartPO::getCurrency, scope.currency()));
        return Optional.ofNullable(po).map(this::toDomain);
    }

    @Override
    public Cart findOrCreate(Cart candidate) {
        CartScope scope = candidate.scope();
        cartMapper.insertIgnore(
                candidate.getId() == null ? IdWorker.getId() : candidate.getId(),
                candidate.getCartNo(),
                scope.tenantId(),
                scope.shopId(),
                scope.userId(),
                scope.currency(),
                candidate.getStatus(),
                candidate.getVersion() == null ? 0L : candidate.getVersion());
        CartPO po = cartMapper.selectByScopeForUpdate(
                scope.tenantId(), scope.shopId(), scope.userId(), scope.currency());
        if (po == null) {
            throw new CartBusinessException(CartErrorCode.CART_CONCURRENT_MODIFIED);
        }
        return toDomain(po);
    }

    @Override
    public void update(Cart cart) {
        long expectedVersion = cart.getVersion() == null ? 0L : cart.getVersion();
        LocalDateTime now = LocalDateTime.now();
        int rows = cartMapper.update(null, Wrappers.<CartPO>lambdaUpdate()
                .eq(CartPO::getId, cart.getId())
                .eq(CartPO::getTenantId, cart.getTenantId())
                .eq(CartPO::getShopId, cart.getShopId())
                .eq(CartPO::getUserId, cart.getUserId())
                .eq(CartPO::getVersion, expectedVersion)
                .set(CartPO::getStatus, cart.getStatus())
                .set(CartPO::getVersion, expectedVersion + 1)
                .set(CartPO::getUpdatedAt, now));
        if (rows == 0) {
            throw new CartBusinessException(CartErrorCode.CART_CONCURRENT_MODIFIED,
                    Map.of("cartId", cart.getId()));
        }
        cart.setVersion(expectedVersion + 1);
        cart.setUpdatedAt(now);
    }

    @Override
    public int incrementVersion(long cartId) {
        return cartMapper.update(null, Wrappers.<CartPO>lambdaUpdate()
                .eq(CartPO::getId, cartId)
                .setSql("version = version + 1")
                .set(CartPO::getUpdatedAt, LocalDateTime.now()));
    }

    private Cart toDomain(CartPO po) {
        return Cart.builder()
                .id(po.getId())
                .cartNo(po.getCartNo())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .userId(po.getUserId())
                .currency(po.getCurrency())
                .status(po.getStatus())
                .version(po.getVersion())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
