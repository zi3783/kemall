package com.kemall.marketing.coupon.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.marketing.coupon.application.command.RevokeCouponCommand;
import com.kemall.marketing.coupon.application.dto.UserCouponDetailResp;
import com.kemall.marketing.coupon.application.service.CouponRevokeAppService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 店铺/租户端用户优惠券管理接口。
 */
@Tag(name = "店铺-用户优惠券")
@RestController
@RequestMapping("/v1/marketing/shop/coupons/instances")
@RequiredArgsConstructor
public class ShopCouponInstanceController {

    private final CouponRevokeAppService revokeAppService;

    @Operation(summary = "撤销用户优惠券（需 Idempotency-Key）")
    @PostMapping("/{couponCode}/revoke")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:revoke', 'marketing:shop:coupon:revoke')")
    public Result<UserCouponDetailResp> revoke(
            @PathVariable String couponCode,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RevokeCouponCommand cmd) {
        return Result.success(revokeAppService.revoke(couponCode, idempotencyKey, cmd));
    }
}
