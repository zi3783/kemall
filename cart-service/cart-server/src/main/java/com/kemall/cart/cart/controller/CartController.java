package com.kemall.cart.cart.controller;

import com.kemall.cart.api.dto.cart.CartInfo;
import com.kemall.cart.api.dto.cart.CreateCartRequest;
import com.kemall.cart.api.dto.cart.UpdateCartStatusRequest;
import com.kemall.cart.cart.application.service.CartAppService;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 购物车接口（需登录，按 scope 定位购物车，不暴露 cartId）。
 */
@RestController
@RequestMapping("/v1/cart")
@RequiredArgsConstructor
@Tag(name = "购物车")
public class CartController {

    private final CartAppService cartAppService;

    @Operation(summary = "按需创建或获取购物车")
    @PostMapping
    public Result<CartInfo> create(@Valid @RequestBody CreateCartRequest request) {
        return Result.success(cartAppService.getOrCreate(requireUserId(), request));
    }

    @Operation(summary = "查询当前购物车")
    @GetMapping
    public Result<CartInfo> current(@RequestParam Long tenantId,
                                    @RequestParam Long shopId,
                                    @RequestParam(required = false) String currency) {
        return Result.success(cartAppService.current(requireUserId(), tenantId, shopId, currency));
    }

    @Operation(summary = "购物车状态管理")
    @PatchMapping("/status")
    public Result<CartInfo> changeStatus(@Valid @RequestBody UpdateCartStatusRequest request) {
        return Result.success(cartAppService.changeStatus(requireUserId(), request));
    }

    @Operation(summary = "清空购物车")
    @DeleteMapping("/items")
    public Result<Void> clear(@RequestParam Long tenantId,
                              @RequestParam Long shopId,
                              @RequestParam(required = false) String currency) {
        cartAppService.clear(requireUserId(), tenantId, shopId, currency);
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
