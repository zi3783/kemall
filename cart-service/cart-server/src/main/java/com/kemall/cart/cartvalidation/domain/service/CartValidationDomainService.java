package com.kemall.cart.cartvalidation.domain.service;

import com.kemall.cart.cartitem.domain.model.CartItem;
import com.kemall.cart.cartvalidation.domain.model.CartItemValidationResult;
import com.kemall.cart.cartvalidation.domain.model.ProductSkuSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;

/**
 * 购物车商品有效性校验规则内核。
 *
 * <p>纯领域逻辑，不依赖 RPC、数据库或 Spring；输入商品快照，输出每项校验结果。</p>
 */
@Service
public class CartValidationDomainService {

    private static final int SKU_ENABLED = 1;

    private static final int SPU_ON_SHELF = 1;

    /**
     * 校验购物车商品。
     *
     * @param items     购物车明细
     * @param snapshots skuId → 最新商品快照；缺失的 SKU 视为不可售
     */
    public List<CartItemValidationResult> validate(List<CartItem> items, Map<Long, ProductSkuSnapshot> snapshots) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Map<Long, ProductSkuSnapshot> snapshotMap = snapshots == null ? Map.of() : snapshots;
        List<CartItemValidationResult> results = new ArrayList<>(items.size());
        for (CartItem item : items) {
            results.add(validateItem(item, snapshotMap.get(item.getSkuId())));
        }
        return results;
    }

    private CartItemValidationResult validateItem(CartItem item, ProductSkuSnapshot snapshot) {
        if (snapshot == null) {
            return result(item, CartItem.VALID_STATUS_SKU_DISABLED, "SKU不存在或已删除", null, false);
        }
        if (!Objects.equals(snapshot.tenantId(), item.getTenantId())
                || !Objects.equals(snapshot.shopId(), item.getShopId())) {
            return result(item, CartItem.VALID_STATUS_UNSELLABLE, "商品归属与购物车不一致", snapshot, false);
        }
        if (!Integer.valueOf(SKU_ENABLED).equals(snapshot.skuStatus())) {
            return result(item, CartItem.VALID_STATUS_SKU_DISABLED, "SKU已禁用", snapshot, false);
        }
        if (!Objects.equals(snapshot.spuId(), item.getSpuId())) {
            return result(item, CartItem.VALID_STATUS_UNSELLABLE, "SKU与SPU关系不一致", snapshot, false);
        }
        if (snapshot.spuStatus() == null) {
            return result(item, CartItem.VALID_STATUS_SPU_OFF_SHELF, "SPU不存在或已删除", snapshot, false);
        }
        if (!Objects.equals(snapshot.spuTenantId(), item.getTenantId())
                || !Objects.equals(snapshot.spuShopId(), item.getShopId())) {
            return result(item, CartItem.VALID_STATUS_UNSELLABLE, "SPU归属与购物车不一致", snapshot, false);
        }
        if (!Integer.valueOf(SPU_ON_SHELF).equals(snapshot.spuStatus())) {
            return result(item, CartItem.VALID_STATUS_SPU_OFF_SHELF, "SPU已下架或未上架", snapshot, false);
        }
        if (!Objects.equals(snapshot.currency(), item.getCurrency())) {
            return result(item, CartItem.VALID_STATUS_UNSELLABLE, "商品币种与购物车不一致", snapshot, false);
        }
        boolean priceChanged = !Objects.equals(snapshot.salePrice(), item.getPriceSnapshot());
        return result(item, CartItem.VALID_STATUS_VALID, null, snapshot, priceChanged);
    }

    private CartItemValidationResult result(CartItem item, int validStatus, String invalidReason,
                                            ProductSkuSnapshot snapshot, boolean priceChanged) {
        return new CartItemValidationResult(
                item.getId(),
                validStatus,
                invalidReason,
                priceChanged,
                snapshot == null ? null : snapshot.salePrice(),
                snapshot == null ? null : snapshot.spuName(),
                snapshot == null ? null : snapshot.skuName(),
                snapshot == null ? null : snapshot.specJson(),
                snapshot == null ? null : snapshot.mainImage(),
                snapshot == null ? item.getCurrency() : snapshot.currency());
    }
}
