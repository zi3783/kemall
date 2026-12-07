package com.kemall.cart.cartitem.application.service;

import com.kemall.cart.api.dto.cartitem.AddCartItemRequest;
import com.kemall.cart.api.dto.cartitem.BatchAddCartItemRequest;
import com.kemall.cart.api.dto.cartitem.UpdateCartItemRequest;
import com.kemall.cart.cart.domain.exception.CartBusinessException;
import com.kemall.cart.cart.domain.exception.CartErrorCode;
import com.kemall.cart.cart.domain.model.Cart;
import com.kemall.cart.cart.domain.model.CartScope;
import com.kemall.cart.cart.domain.repository.CartRepository;
import com.kemall.cart.cartitem.domain.exception.CartItemBusinessException;
import com.kemall.cart.cartitem.domain.exception.CartItemErrorCode;
import com.kemall.cart.cartitem.domain.model.CartItem;
import com.kemall.cart.cartitem.domain.repository.CartItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 购物车明细应用服务。
 *
 * <p>死锁防护：涉及多条 item 的写操作（deleteItems）先 Collections.sort，
 * Repository 层 assert 升序后逐条 UPDATE。</p>
 */
@Service
@RequiredArgsConstructor
public class CartItemAppService {

    private final CartRepository cartRepository;

    private final CartItemRepository cartItemRepository;

    // ===== 加购 =====

    /** 单条加购：同 SKU 合并；软删记录复活；全新 SKU 插入。 */
    @Transactional(rollbackFor = Exception.class)
    public void addItem(long userId, long tenantId, long shopId, String currency, AddCartItemRequest req) {
        validateQuantity(req.getQuantity());
        Cart cart = cartRepository.findOrCreate(Cart.create(
                CartScope.of(userId, tenantId, shopId, currency), "placeholder"));

        // 活跃记录 → 合并 quantity
        Optional<CartItem> active = cartItemRepository.findBySkuInCart(cart.getId(), req.getSkuId());
        if (active.isPresent()) {
            CartItem item = active.get();
            item.setQuantity(item.getQuantity() + req.getQuantity());
            cartItemRepository.updateBasic(item);
            return;
        }

        // 软删记录 → 复活 + 合并
        Optional<CartItem> deleted = cartItemRepository.findBySkuIncludeDeleted(cart.getId(), req.getSkuId());
        if (deleted.isPresent()) {
            cartItemRepository.reviveAndMergeQuantity(deleted.get().getId(), req.getQuantity());
            return;
        }

        // 全新明细 → insert（快照字段留 null，valid_status=待校验）
        CartItem item = CartItem.builder()
                .tenantId(tenantId)
                .shopId(shopId)
                .cartId(cart.getId())
                .spuId(req.getSpuId())
                .skuId(req.getSkuId())
                .quantity(req.getQuantity())
                .selected(Boolean.TRUE)   // 新加入默认选中
                .validStatus(CartItem.VALID_STATUS_PENDING)
                .currency(currency)
                .build();
        cartItemRepository.insert(item);
    }

    /** 批量加购：同批次内 SKU 去重后逐条 addItem。 */
    @Transactional(rollbackFor = Exception.class)
    public void batchAddItems(long userId, long tenantId, long shopId, String currency,
                              BatchAddCartItemRequest req) {
        if (req.getItems() == null || req.getItems().isEmpty()) {
            throw new CartItemBusinessException(CartItemErrorCode.BATCH_ADD_TOO_LARGE);
        }
        if (req.getItems().size() > 50) {
            throw new CartItemBusinessException(CartItemErrorCode.BATCH_ADD_TOO_LARGE);
        }
        // 校验同批次内 SKU 不重复
        Set<Long> seen = new HashSet<>();
        for (AddCartItemRequest r : req.getItems()) {
            if (!seen.add(r.getSkuId())) {
                throw new CartItemBusinessException(CartItemErrorCode.SKU_DUPLICATE_IN_REQUEST,
                        Map.of("skuId", r.getSkuId()));
            }
            validateQuantity(r.getQuantity());
        }
        for (AddCartItemRequest r : req.getItems()) {
            addItem(userId, tenantId, shopId, currency, r);
        }
    }

    // ===== 更新 =====

    /** 更新单条明细：verifyScope → PATCH null 不改。 */
    @Transactional(rollbackFor = Exception.class)
    public void updateItem(long userId, long tenantId, long shopId, String currency,
                           long itemId, UpdateCartItemRequest req) {
        Cart cart = verifyCartScope(userId, tenantId, shopId, currency);
        CartItem item = cartItemRepository.findByIdAndCartId(itemId, cart.getId())
                .orElseThrow(() -> new CartItemBusinessException(CartItemErrorCode.CART_ITEM_NOT_FOUND,
                        Map.of("itemId", itemId)));

        if (req.getQuantity() != null) {
            validateQuantity(req.getQuantity());
            item.setQuantity(req.getQuantity());
        }
        if (req.getSelected() != null) {
            item.setSelected(req.getSelected());
        }
        cartItemRepository.updateBasic(item);
    }

    // ===== 删除 =====

    /** 批量软删：verifyScope → itemIds 升序 → 逐条 delete（Repository 内部逐条加锁）。 */
    @Transactional(rollbackFor = Exception.class)
    public void deleteItems(long userId, long tenantId, long shopId, String currency, List<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return;
        }
        if (itemIds.size() > 100) {
            throw new CartItemBusinessException(CartItemErrorCode.BATCH_DELETE_TOO_LARGE);
        }
        Cart cart = verifyCartScope(userId, tenantId, shopId, currency);
        // verifyScope 每条 item 都属于当前 cart
        for (Long id : itemIds) {
            boolean exists = cartItemRepository.findByIdAndCartId(id, cart.getId()).isPresent();
            if (!exists) {
                throw new CartItemBusinessException(CartItemErrorCode.CART_ITEM_NOT_FOUND,
                        Map.of("itemId", id));
            }
        }
        // 升序防死锁
        List<Long> sorted = new ArrayList<>(itemIds);
        Collections.sort(sorted);
        cartItemRepository.softDeleteByIdsSorted(sorted);
    }

    // ===== 批量操作 =====

    /** 全选 / 取消全选：findActiveByCartId（返回已升序）→ 逐条 updateBasic。 */
    @Transactional(rollbackFor = Exception.class)
    public void setSelectedAll(long userId, long tenantId, long shopId, String currency, boolean selected) {
        Cart cart = verifyCartScope(userId, tenantId, shopId, currency);
        List<CartItem> items = cartItemRepository.findActiveByCartId(cart.getId());
        if (items.isEmpty()) {
            throw new CartItemBusinessException(CartItemErrorCode.SELECTED_ALL_SCOPE_INVALID);
        }
        for (CartItem item : items) {
            if (!Objects.equals(item.getSelected(), selected)) {
                item.setSelected(selected);
                cartItemRepository.updateBasic(item);
            }
        }
    }

    // ===== 辅助 =====

    private Cart verifyCartScope(long userId, long tenantId, long shopId, String currency) {
        Cart cart = cartRepository.find(CartScope.of(userId, tenantId, shopId, currency))
                .orElseThrow(() -> new CartBusinessException(CartErrorCode.CART_NOT_FOUND));
        if (!cart.isActive()) {
            throw new CartBusinessException(CartErrorCode.CART_CONCURRENT_MODIFIED,
                    Map.of("cartId", cart.getId()));
        }
        return cart;
    }

    private void validateQuantity(Integer quantity) {
        if (quantity == null || quantity < 1 || quantity > 9999) {
            throw new CartItemBusinessException(CartItemErrorCode.QUANTITY_INVALID);
        }
    }
}
