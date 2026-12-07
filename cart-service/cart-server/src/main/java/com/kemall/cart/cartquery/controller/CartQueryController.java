package com.kemall.cart.cartquery.controller;

import com.kemall.cart.api.dto.cartquery.CartDetailInfo;
import com.kemall.cart.api.dto.cartquery.CartSummaryInfo;
import com.kemall.cart.api.dto.cartquery.ShopCartInfo;
import com.kemall.cart.cartquery.application.service.CartQueryAppService;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 购物车只读查询接口。
 */
@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
@Tag(name = "购物车查询")
public class CartQueryController {

    private final CartQueryAppService cartQueryAppService;

    @Operation(summary = "查询单店铺购物车详情")
    @GetMapping("/cart/detail")
    public Result<CartDetailInfo> detail(@RequestParam Long tenantId,
                                         @RequestParam Long shopId,
                                         @RequestParam(required = false) String currency) {
        return Result.success(cartQueryAppService.detail(requireUserId(), tenantId, shopId, currency));
    }

    @Operation(summary = "查询当前用户跨店铺购物车列表")
    @GetMapping("/carts")
    public Result<List<ShopCartInfo>> list() {
        return Result.success(cartQueryAppService.listByUser(requireUserId()));
    }

    @Operation(summary = "查询当前用户购物车汇总")
    @GetMapping("/cart/summary")
    public Result<CartSummaryInfo> summary() {
        return Result.success(cartQueryAppService.summary(requireUserId()));
    }

    private long requireUserId() {
        Long userId = UserContext.currentUserId();
        if (userId == null) {
            throw new BusinessException(ErrorCodes.UNAUTHORIZED);
        }
        return userId;
    }
}
