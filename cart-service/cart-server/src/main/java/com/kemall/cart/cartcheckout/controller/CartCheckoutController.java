package com.kemall.cart.cartcheckout.controller;

import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewRequest;
import com.kemall.cart.cartcheckout.application.service.CartCheckoutAppService;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 购物车结算预览接口。
 */
@RestController
@RequestMapping("/v1/cart/checkout")
@RequiredArgsConstructor
@Tag(name = "购物车结算")
public class CartCheckoutController {

    private final CartCheckoutAppService cartCheckoutAppService;

    @Operation(summary = "结算预览")
    @PostMapping("/preview")
    public Result<CheckoutPreviewInfo> preview(@RequestBody(required = false) CheckoutPreviewRequest request) {
        return Result.success(cartCheckoutAppService.preview(requireUserId(), request));
    }

    private long requireUserId() {
        Long userId = UserContext.currentUserId();
        if (userId == null) {
            throw new BusinessException(ErrorCodes.UNAUTHORIZED);
        }
        return userId;
    }
}
