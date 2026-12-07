package com.kemall.cart.cartquery.application.service;

import com.kemall.cart.api.dto.cartquery.CartDetailInfo;
import com.kemall.cart.api.dto.cartquery.CartItemDetailInfo;
import com.kemall.cart.api.dto.cartquery.CartSummaryInfo;
import com.kemall.cart.api.dto.cartquery.ShopCartInfo;
import com.kemall.cart.cart.domain.model.Cart;
import com.kemall.cart.cart.domain.model.CartScope;
import com.kemall.cart.cart.domain.repository.CartRepository;
import com.kemall.cart.cartquery.infrastructure.persistence.entity.CartItemViewPO;
import com.kemall.cart.cartquery.infrastructure.persistence.mapper.CartQueryMapper;
import com.kemall.cart.cartvalidation.application.service.CartValidationAppService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 购物车只读查询应用服务。
 */
@Service
@RequiredArgsConstructor
public class CartQueryAppService {

    private static final int VALID = 1;

    private final CartRepository cartRepository;

    private final CartQueryMapper cartQueryMapper;

    private final CartValidationAppService cartValidationAppService;

    /** 单店铺购物车详情。 */
    public CartDetailInfo detail(long userId, Long tenantId, Long shopId, String currency) {
        CartScope scope = CartScope.of(userId, tenantId, shopId, currency);
        Cart cart = cartRepository.find(scope).orElse(null);
        if (cart == null) {
            return emptyDetail(scope);
        }
        // M5.8: 每次查询前触发实时校验 —— 拉最新 valid_status + price_snapshot
        cartValidationAppService.revalidateCartItems(cart.getId());
        List<CartItemViewPO> views = cartQueryMapper.selectByScope(
                userId, scope.tenantId(), scope.shopId(), scope.currency());
        return assemble(cart.getId(), cart.getCartNo(), scope.tenantId(), scope.shopId(), scope.currency(),
                cart.getStatus(), cart.getUpdatedAt(), views);
    }

    /** 当前用户跨店铺购物车列表（仅非空购物车）。 */
    @Transactional(readOnly = true)
    public List<ShopCartInfo> listByUser(long userId) {
        return groupByCart(cartQueryMapper.selectByUser(userId)).values().stream()
                .map(this::assembleShopCart)
                .toList();
    }

    /** 当前用户跨店铺购物车详情（供结算预览复用）。 */
    @Transactional(readOnly = true)
    public List<CartDetailInfo> listDetailsByUser(long userId) {
        return groupByCart(cartQueryMapper.selectByUser(userId)).values().stream()
                .map(this::assembleFromViews)
                .toList();
    }

    /** 当前用户购物车汇总。 */
    @Transactional(readOnly = true)
    public CartSummaryInfo summary(long userId) {
        List<CartItemViewPO> views = cartQueryMapper.selectByUser(userId);
        Set<Long> cartIds = new HashSet<>();
        int itemCount = views.size();
        int totalQuantity = 0;
        int selectedCount = 0;
        int selectedQuantity = 0;
        for (CartItemViewPO view : views) {
            cartIds.add(view.getCartId());
            int quantity = quantityOf(view);
            totalQuantity += quantity;
            if (isSelected(view)) {
                selectedCount++;
                selectedQuantity += quantity;
            }
        }
        return CartSummaryInfo.builder()
                .cartCount(cartIds.size())
                .itemCount(itemCount)
                .totalQuantity(totalQuantity)
                .selectedCount(selectedCount)
                .selectedQuantity(selectedQuantity)
                .build();
    }

    private Map<Long, List<CartItemViewPO>> groupByCart(List<CartItemViewPO> views) {
        return views.stream().collect(Collectors.groupingBy(
                CartItemViewPO::getCartId, LinkedHashMap::new, Collectors.toList()));
    }

    private CartDetailInfo assembleFromViews(List<CartItemViewPO> views) {
        CartItemViewPO head = views.get(0);
        return assemble(head.getCartId(), head.getCartNo(), head.getTenantId(), head.getShopId(),
                head.getCurrency(), head.getCartStatus(), head.getCartUpdatedAt(), views);
    }

    private CartDetailInfo assemble(Long cartId, String cartNo, Long tenantId, Long shopId, String currency,
                                    Integer status, LocalDateTime updatedAt, List<CartItemViewPO> views) {
        List<CartItemDetailInfo> validItems = new ArrayList<>();
        List<CartItemDetailInfo> invalidItems = new ArrayList<>();
        int totalQuantity = 0;
        int selectedCount = 0;
        int selectedQuantity = 0;
        long selectedAmount = 0L;
        for (CartItemViewPO view : views) {
            CartItemDetailInfo item = toDetail(view);
            totalQuantity += item.getQuantity();
            if (Boolean.TRUE.equals(item.getSelected())) {
                selectedCount++;
                selectedQuantity += item.getQuantity();
                if (Integer.valueOf(VALID).equals(item.getValidStatus())) {
                    selectedAmount += item.getSubtotal();
                }
            }
            if (Integer.valueOf(VALID).equals(item.getValidStatus())) {
                validItems.add(item);
            } else {
                invalidItems.add(item);
            }
        }
        return CartDetailInfo.builder()
                .cartId(cartId)
                .cartNo(cartNo)
                .tenantId(tenantId)
                .shopId(shopId)
                .currency(currency)
                .status(status)
                .itemCount(views.size())
                .totalQuantity(totalQuantity)
                .selectedCount(selectedCount)
                .selectedQuantity(selectedQuantity)
                .selectedAmount(selectedAmount)
                .validItems(validItems)
                .invalidItems(invalidItems)
                .updatedAt(updatedAt)
                .build();
    }

    private ShopCartInfo assembleShopCart(List<CartItemViewPO> views) {
        CartItemViewPO head = views.get(0);
        int totalQuantity = 0;
        int selectedCount = 0;
        int selectedQuantity = 0;
        long selectedAmount = 0L;
        for (CartItemViewPO view : views) {
            int quantity = quantityOf(view);
            totalQuantity += quantity;
            if (isSelected(view)) {
                selectedCount++;
                selectedQuantity += quantity;
                if (isValid(view)) {
                    selectedAmount += subtotalOf(view);
                }
            }
        }
        return ShopCartInfo.builder()
                .cartId(head.getCartId())
                .cartNo(head.getCartNo())
                .tenantId(head.getTenantId())
                .shopId(head.getShopId())
                .currency(head.getCurrency())
                .status(head.getCartStatus())
                .itemCount(views.size())
                .totalQuantity(totalQuantity)
                .selectedCount(selectedCount)
                .selectedQuantity(selectedQuantity)
                .selectedAmount(selectedAmount)
                .updatedAt(head.getCartUpdatedAt())
                .build();
    }

    private CartDetailInfo emptyDetail(CartScope scope) {
        return CartDetailInfo.builder()
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .currency(scope.currency())
                .itemCount(0)
                .totalQuantity(0)
                .selectedCount(0)
                .selectedQuantity(0)
                .selectedAmount(0L)
                .validItems(List.of())
                .invalidItems(List.of())
                .build();
    }

    private CartItemDetailInfo toDetail(CartItemViewPO view) {
        return CartItemDetailInfo.builder()
                .itemId(view.getItemId())
                .spuId(view.getSpuId())
                .skuId(view.getSkuId())
                .productName(view.getProductName())
                .skuName(view.getSkuName())
                .specJson(view.getSkuSpecJson())
                .mainImage(view.getMainImage())
                .quantity(quantityOf(view))
                .selected(isSelected(view))
                .validStatus(view.getValidStatus())
                .invalidReason(view.getInvalidReason())
                .priceSnapshot(view.getPriceSnapshot() == null ? 0L : view.getPriceSnapshot())
                .currency(view.getItemCurrency())
                .priceSnapshotAt(view.getPriceSnapshotAt())
                .subtotal(subtotalOf(view))
                .createdAt(view.getItemCreatedAt())
                .build();
    }

    private boolean isSelected(CartItemViewPO view) {
        return Integer.valueOf(1).equals(view.getSelected());
    }

    private boolean isValid(CartItemViewPO view) {
        return Integer.valueOf(VALID).equals(view.getValidStatus());
    }

    private int quantityOf(CartItemViewPO view) {
        return view.getQuantity() == null ? 0 : view.getQuantity();
    }

    private long subtotalOf(CartItemViewPO view) {
        long price = view.getPriceSnapshot() == null ? 0L : view.getPriceSnapshot();
        return price * quantityOf(view);
    }
}
