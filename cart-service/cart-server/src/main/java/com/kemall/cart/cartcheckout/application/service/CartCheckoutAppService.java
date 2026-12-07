package com.kemall.cart.cartcheckout.application.service;

import com.kemall.cart.api.dto.cartcheckout.CheckoutGroupInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutLineInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewRequest;
import com.kemall.cart.api.dto.cartquery.CartDetailInfo;
import com.kemall.cart.api.dto.cartquery.CartItemDetailInfo;
import com.kemall.cart.cartcheckout.domain.exception.CartCheckoutBusinessException;
import com.kemall.cart.cartcheckout.domain.exception.CartCheckoutErrorCode;
import com.kemall.cart.cartquery.application.service.CartQueryAppService;
import com.kemall.cart.cartvalidation.application.service.CartValidationAppService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 购物车结算预览应用服务。
 *
 * <p>本期不接 RPC：只按已存的 valid_status 过滤失效商品，金额使用 price_snapshot；
 * 重新校验商品、刷新价格由后续 Dubbo 接入后补充。</p>
 */
@Service
@RequiredArgsConstructor
public class CartCheckoutAppService {

    private static final int VALID = 1;

    private final CartQueryAppService cartQueryAppService;

    private final CartValidationAppService cartValidationAppService;

    @Transactional(readOnly = true)
    public CheckoutPreviewInfo preview(long userId, CheckoutPreviewRequest request) {
        CheckoutPreviewRequest safeRequest = request == null ? new CheckoutPreviewRequest() : request;
        List<CartDetailInfo> details = resolveDetails(userId, safeRequest);

        // M7.3 + M7.4: 对每个 cart 实时重校验 —— valid_status + price_snapshot 已是最新
        for (CartDetailInfo d : details) {
            if (d.getCartId() != null) {
                cartValidationAppService.revalidateCartItems(d.getCartId());
            }
        }

        List<CheckoutLineInfo> invalidItems = new ArrayList<>();
        List<CheckoutGroupInfo> groups = new ArrayList<>();
        boolean hasSelected = false;
        for (CartDetailInfo detail : details) {
            List<CartItemDetailInfo> items = new ArrayList<>();
            if (detail.getValidItems() != null) {
                items.addAll(detail.getValidItems());
            }
            if (detail.getInvalidItems() != null) {
                items.addAll(detail.getInvalidItems());
            }
            List<CheckoutLineInfo> lines = new ArrayList<>();
            int totalQuantity = 0;
            long totalAmount = 0L;
            for (CartItemDetailInfo item : items) {
                if (!Boolean.TRUE.equals(item.getSelected())) {
                    continue;
                }
                hasSelected = true;
                if (!Integer.valueOf(VALID).equals(item.getValidStatus())) {
                    invalidItems.add(toLine(item));
                    continue;
                }
                lines.add(toLine(item));
                totalQuantity += item.getQuantity() == null ? 0 : item.getQuantity();
                totalAmount += item.getSubtotal() == null ? 0L : item.getSubtotal();
            }
            if (!lines.isEmpty()) {
                groups.add(CheckoutGroupInfo.builder()
                        .cartId(detail.getCartId())
                        .cartNo(detail.getCartNo())
                        .tenantId(detail.getTenantId())
                        .shopId(detail.getShopId())
                        .currency(detail.getCurrency())
                        .itemCount(lines.size())
                        .totalQuantity(totalQuantity)
                        .totalAmount(totalAmount)
                        .lines(lines)
                        .build());
            }
        }
        if (!hasSelected) {
            throw new CartCheckoutBusinessException(CartCheckoutErrorCode.CHECKOUT_NO_SELECTED_ITEMS);
        }
        if (groups.isEmpty()) {
            throw new CartCheckoutBusinessException(CartCheckoutErrorCode.CHECKOUT_NO_VALID_ITEMS);
        }
        return CheckoutPreviewInfo.builder()
                .groups(groups)
                .invalidItems(invalidItems)
                .groupCount(groups.size())
                .build();
    }

    private List<CartDetailInfo> resolveDetails(long userId, CheckoutPreviewRequest request) {
        boolean hasTenant = request.getTenantId() != null;
        boolean hasShop = request.getShopId() != null;
        if (hasTenant != hasShop) {
            throw new CartCheckoutBusinessException(CartCheckoutErrorCode.CHECKOUT_SCOPE_INVALID);
        }
        if (hasTenant) {
            return List.of(cartQueryAppService.detail(
                    userId, request.getTenantId(), request.getShopId(), request.getCurrency()));
        }
        List<CartDetailInfo> details = cartQueryAppService.listDetailsByUser(userId);
        String currency = normalizeCurrency(request.getCurrency());
        if (currency == null) {
            return details;
        }
        return details.stream()
                .filter(detail -> currency.equalsIgnoreCase(detail.getCurrency()))
                .toList();
    }

    private String normalizeCurrency(String currency) {
        return currency == null || currency.isBlank() ? null : currency.trim().toUpperCase(Locale.ROOT);
    }

    private CheckoutLineInfo toLine(CartItemDetailInfo item) {
        return CheckoutLineInfo.builder()
                .itemId(item.getItemId())
                .spuId(item.getSpuId())
                .skuId(item.getSkuId())
                .productName(item.getProductName())
                .skuName(item.getSkuName())
                .specJson(item.getSpecJson())
                .mainImage(item.getMainImage())
                .quantity(item.getQuantity())
                .priceSnapshot(item.getPriceSnapshot())
                .currency(item.getCurrency())
                .subtotal(item.getSubtotal())
                .build();
    }
}
