package com.kemall.trade.order.application.service;

import com.kemall.cart.api.dto.cartcheckout.CheckoutGroupInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewInfo;
import com.kemall.product.api.rpc.ProductSkuSnapshotRpcInfo;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.ProductCatalogGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 结算上下文装配（结算试算与下单两条链路共用）。
 *
 * <p>负责购物车分组筛选、币种一致性、SKU 快照批量加载与可售校验，
 * 避免结算接口与下单接口出现口径差异。</p>
 */
@Component
@RequiredArgsConstructor
public class CheckoutGroupSupport {

    private final ProductCatalogGateway productCatalogGateway;

    /**
     * 按店铺筛选可结算分组（shopId 为空表示跨店铺全量）。
     */
    public List<CheckoutGroupInfo> selectGroups(CheckoutPreviewInfo preview, Long shopId) {
        List<CheckoutGroupInfo> groups = preview.getGroups() == null ? List.of() : preview.getGroups();
        List<CheckoutGroupInfo> selected = shopId == null
                ? groups : groups.stream().filter(g -> shopId.equals(g.getShopId())).toList();
        return selected.stream()
                .sorted(Comparator.comparing(CheckoutGroupInfo::getShopId))
                .toList();
    }

    /**
     * 币种一致性：全部店铺分组必须同币种（跨币种禁止汇总）。
     */
    public String resolveCurrency(List<CheckoutGroupInfo> groups) {
        String currency = null;
        for (CheckoutGroupInfo group : groups) {
            String current = group.getCurrency() == null ? null
                    : group.getCurrency().trim().toUpperCase(Locale.ROOT);
            if (currency == null) {
                currency = current;
            } else if (!currency.equals(current)) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_CURRENCY_MISMATCH,
                        Map.of("expected", currency, "actual", String.valueOf(current)));
            }
        }
        if (currency == null || currency.isBlank()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_CART_EMPTY);
        }
        return currency;
    }

    /**
     * 批量加载 SKU 快照（网关内部按 100 条分片）。
     */
    public Map<Long, ProductSkuSnapshotRpcInfo> loadSnapshots(Collection<Long> skuIds) {
        return productCatalogGateway.batchGetSkuSnapshots(List.copyOf(skuIds));
    }

    /**
     * 校验 SKU 可售、归属当前租户/店铺，且销售模式与下单链路一致。
     *
     * <p>销售模式为商品层渠道隔离：普通链路只能买 {@code sale_mode=1}，秒杀链路只能买
     * {@code sale_mode=2}；库存不区分渠道，靠商品集合互斥保证两条链路不争抢同一份库存。</p>
     */
    public void assertSkuSellable(ProductSkuSnapshotRpcInfo snapshot, long tenantId, long shopId,
                                  long skuId, int expectedSaleMode) {
        boolean sellable = snapshot != null
                && Integer.valueOf(1).equals(snapshot.getSkuStatus())
                && Integer.valueOf(1).equals(snapshot.getSpuStatus())
                && snapshot.getSpuTenantId() != null && snapshot.getSpuTenantId() == tenantId
                && snapshot.getSpuShopId() != null && snapshot.getSpuShopId() == shopId;
        if (sellable) {
            int saleMode = snapshot.getSaleMode() == null
                    ? ProductSkuSnapshotRpcInfo.SALE_MODE_NORMAL : snapshot.getSaleMode();
            if (saleMode != expectedSaleMode) {
                throw new OrderBusinessException(
                        expectedSaleMode == ProductSkuSnapshotRpcInfo.SALE_MODE_SECKILL
                                ? OrderErrorCode.ORDER_NOT_SECKILL_SKU
                                : OrderErrorCode.ORDER_SALE_MODE_CONFLICT,
                        Map.of("skuId", String.valueOf(skuId), "saleMode", saleMode));
            }
            return;
        }
        throw new OrderBusinessException(OrderErrorCode.ORDER_SKU_SNAPSHOT_INVALID,
                Map.of("skuId", String.valueOf(skuId)));
    }
}
