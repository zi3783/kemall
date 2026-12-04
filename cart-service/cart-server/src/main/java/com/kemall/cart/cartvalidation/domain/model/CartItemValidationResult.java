package com.kemall.cart.cartvalidation.domain.model;

/**
 * 单个购物车商品的校验结果（值对象）。
 *
 * <p>同时携带最新商品快照，便于后续接入 RPC 后一次性回写
 * valid_status / invalid_reason / 展示快照 / 价格。</p>
 */
public record CartItemValidationResult(
        Long itemId,
        int validStatus,
        String invalidReason,
        boolean priceChanged,
        Long newPrice,
        String productName,
        String skuName,
        String specJson,
        String mainImage,
        String currency
) {
}
