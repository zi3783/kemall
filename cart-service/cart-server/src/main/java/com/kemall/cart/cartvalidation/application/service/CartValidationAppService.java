package com.kemall.cart.cartvalidation.application.service;

import com.kemall.cart.cart.domain.repository.CartRepository;
import com.kemall.cart.cartitem.domain.model.CartItem;
import com.kemall.cart.cartitem.domain.repository.CartItemRepository;
import com.kemall.cart.cartvalidation.domain.gateway.ProductCatalogGateway;
import com.kemall.cart.cartvalidation.domain.model.CartItemValidationResult;
import com.kemall.cart.cartvalidation.domain.model.ProductSkuSnapshot;
import com.kemall.cart.cartvalidation.domain.service.CartValidationDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 购物车明细实时校验应用服务。
 *
 * <p>在 CartQuery.detail() / CartCheckout.preview() 等入口被调起：
 * 事务内拉 cart 下所有 active items → 分批 Dubbo 查 SKU 快照（Consumer 侧 100 条/片，
 * Provider 侧硬上限 200 防 OOM）→ 领域层校验 → 按 itemId 升序逐条回写 valid_status + price_snapshot
 * → bump cart.version。</p>
 *
 * <p>死锁防护：回写前 itemId 升序 + Repository 内 assert sorted + 逐条 UPDATE。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CartValidationAppService {

    /** Consumer 侧 Dubbo 分片大小（≤ Provider 硬上限 200） */
    private static final int SKU_BATCH = 100;

    /** 单 cart item 软保护上限，触发告警后继续执行 */
    private static final int MAX_CART_ITEMS = 500;

    private final CartItemRepository cartItemRepository;

    private final CartRepository cartRepository;

    private final ProductCatalogGateway productCatalogGateway;

    private final CartValidationDomainService cartValidationDomainService;

    /**
     * 重校验指定购物车下所有 active 明细的商品有效性。
     */
    @Transactional(rollbackFor = Exception.class)
    public void revalidateCartItems(long cartId) {
        List<CartItem> items = cartItemRepository.findActiveByCartId(cartId);
        if (items.isEmpty()) {
            return;
        }
        if (items.size() > MAX_CART_ITEMS) {
            log.warn("[CART][VALIDATION] cartId={} item count {} exceeds soft limit {}, continuing",
                    cartId, items.size(), MAX_CART_ITEMS);
        }

        // 1) 去重 + 升序（防 Provider 侧内部锁顺序问题；也让 Cache key 有序）
        List<Long> skuIds = items.stream()
                .map(CartItem::getSkuId)
                .distinct()
                .sorted()
                .toList();

        // 2) Consumer 侧分片批调 —— 100 条/片（Provider 硬上限 200）
        Map<Long, ProductSkuSnapshot> allSnapshots = new HashMap<>(skuIds.size() * 2);
        for (List<Long> partition : partition(skuIds, SKU_BATCH)) {
            Map<Long, ProductSkuSnapshot> chunk = productCatalogGateway.getSnapshots(partition);
            if (chunk != null) {
                allSnapshots.putAll(chunk);
            }
        }

        // 3) 领域层校验（RPC 失败时 allSnapshots 空 → 所有 item 判定为 SKU 不存在 → fail-close）
        List<CartItemValidationResult> results = cartValidationDomainService.validate(items, allSnapshots);

        // 4) 把校验结果回写到 CartItem，按 itemId 升序（Repository 内逐条 UPDATE 防死锁）
        LocalDateTime now = LocalDateTime.now();
        List<CartItem> toUpdate = new ArrayList<>(items.size());
        for (CartItem item : items) {
            CartItemValidationResult r = findResult(results, item.getId());
            if (r != null) {
                item.setValidStatus(r.validStatus());
                item.setInvalidReason(r.invalidReason());
                item.setPriceSnapshot(r.newPrice());
                item.setPriceSnapshotAt(now);
                if (r.priceChanged() && r.newPrice() != null) {
                    // 价格变化触发快照更新，下次查询直接看最新价
                }
            }
            toUpdate.add(item);
        }
        Collections.sort(toUpdate, (a, b) -> Long.compare(a.getId(), b.getId()));
        cartItemRepository.updateValidationResultSorted(toUpdate, now);

        // 5) bump cart 版本
        int bumped = cartRepository.incrementVersion(cartId);
        if (bumped == 0) {
            log.warn("[CART][VALIDATION] cartId={} incrementVersion returned 0 (not found or concurrent)", cartId);
        }
    }

    private CartItemValidationResult findResult(List<CartItemValidationResult> results, long itemId) {
        for (CartItemValidationResult r : results) {
            if (r.itemId() != null && r.itemId() == itemId) {
                return r;
            }
        }
        return null;
    }

    /** 原生 Java 分片（项目无 Guava）。 */
    private static List<List<Long>> partition(List<Long> list, int size) {
        if (list.isEmpty()) {
            return Collections.emptyList();
        }
        int total = list.size();
        int count = (total + size - 1) / size;
        List<List<Long>> partitions = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int from = i * size;
            int to = Math.min(from + size, total);
            partitions.add(list.subList(from, to));
        }
        return partitions;
    }
}
