package com.kemall.cart.cartitem.controller;

import com.kemall.cart.api.dto.cartitem.AddCartItemRequest;
import com.kemall.cart.api.dto.cartitem.BatchAddCartItemRequest;
import com.kemall.cart.api.dto.cartitem.UpdateCartItemRequest;
import com.kemall.cart.cartitem.application.service.CartItemAppService;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/**
 * 购物车明细接口（需登录，按 scope 定位购物车）。
 */
@RestController
@RequestMapping("/v1/cartItem")
@RequiredArgsConstructor
@Tag(name = "购物车明细")
public class CartItemController {

    private final CartItemAppService cartItemAppService;

    @Operation(summary = "加购 SKU")
    @PostMapping("/items")
    public Result<Void> add(@Valid @RequestBody AddCartItemRequest request,
                            @RequestParam Long tenantId,
                            @RequestParam Long shopId,
                            @RequestParam(required = false) String currency) {
        cartItemAppService.addItem(requireUserId(), tenantId, shopId, currency, request);
        return Result.success();
    }

    @Operation(summary = "批量加购")
    @PostMapping("/items/batch")
    public Result<Void> batchAdd(@Valid @RequestBody BatchAddCartItemRequest request,
                                 @RequestParam Long tenantId,
                                 @RequestParam Long shopId,
                                 @RequestParam(required = false) String currency) {
        cartItemAppService.batchAddItems(requireUserId(), tenantId, shopId, currency, request);
        return Result.success();
    }

    @Operation(summary = "修改明细")
    @PatchMapping("/items/{itemId}")
    public Result<Void> update(@PathVariable Long itemId,
                               @Valid @RequestBody UpdateCartItemRequest request,
                               @RequestParam Long tenantId,
                               @RequestParam Long shopId,
                               @RequestParam(required = false) String currency) {
        cartItemAppService.updateItem(requireUserId(), tenantId, shopId, currency, itemId, request);
        return Result.success();
    }

    @Operation(summary = "删除单条明细")
    @DeleteMapping("/items/{itemId}")
    public Result<Void> deleteOne(@PathVariable Long itemId,
                                  @RequestParam Long tenantId,
                                  @RequestParam Long shopId,
                                  @RequestParam(required = false) String currency) {
        cartItemAppService.deleteItems(requireUserId(), tenantId, shopId, currency, List.of(itemId));
        return Result.success();
    }

    @Operation(summary = "批量删除明细")
    @DeleteMapping("/items")
    public Result<Void> deleteBatch(@RequestParam String itemIds,
                                    @RequestParam Long tenantId,
                                    @RequestParam Long shopId,
                                    @RequestParam(required = false) String currency) {
        List<Long> ids = Arrays.stream(itemIds.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::parseLong)
                .toList();
        cartItemAppService.deleteItems(requireUserId(), tenantId, shopId, currency, ids);
        return Result.success();
    }

    @Operation(summary = "全选")
    @PatchMapping("/items/select-all")
    public Result<Void> selectAll(@RequestParam Long tenantId,
                                  @RequestParam Long shopId,
                                  @RequestParam(required = false) String currency) {
        cartItemAppService.setSelectedAll(requireUserId(), tenantId, shopId, currency, true);
        return Result.success();
    }

    @Operation(summary = "取消全选")
    @PatchMapping("/items/unselect-all")
    public Result<Void> unselectAll(@RequestParam Long tenantId,
                                    @RequestParam Long shopId,
                                    @RequestParam(required = false) String currency) {
        cartItemAppService.setSelectedAll(requireUserId(), tenantId, shopId, currency, false);
        return Result.success();
    }

    private long requireUserId() {
        Long userId = UserContext.currentUserId();
        if (userId == null) {
            throw new BusinessException(ErrorCodes.UNAUTHORIZED);
        }
        return userId;
    }
}
