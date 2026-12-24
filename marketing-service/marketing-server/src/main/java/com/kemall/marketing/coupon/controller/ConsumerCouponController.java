package com.kemall.marketing.coupon.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.marketing.coupon.application.command.ReceiveCouponCommand;
import com.kemall.marketing.coupon.application.dto.AvailableCouponResp;
import com.kemall.marketing.coupon.application.dto.ReceiveCouponResp;
import com.kemall.marketing.coupon.application.dto.UserCouponDetailResp;
import com.kemall.marketing.coupon.application.dto.UserCouponResp;
import com.kemall.marketing.coupon.application.service.CouponQueryAppService;
import com.kemall.marketing.coupon.application.service.CouponReceiveAppService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消费者优惠券接口。
 *
 * <p>租户与店铺上下文统一取自 {@code UserContext.requiredConsumerSpace()}，
 * 不信任调用方传入的租户参数。</p>
 */
@Tag(name = "消费者-优惠券")
@RestController
@RequestMapping("/v1/marketing/consumer/coupons")
@RequiredArgsConstructor
public class ConsumerCouponController {

    private final CouponQueryAppService queryAppService;
    private final CouponReceiveAppService receiveAppService;

    @Operation(summary = "当前店铺可领取优惠券列表")
    @GetMapping("/available")
    public Result<PageResult<AvailableCouponResp>> available(@RequestParam(defaultValue = "1") int page,
                                                             @RequestParam(defaultValue = "20") int size) {
        return Result.success(queryAppService.pageAvailable(page, size));
    }

    @Operation(summary = "领取优惠券（一次一张，需 Idempotency-Key）")
    @PostMapping("/receive")
    public Result<ReceiveCouponResp> receive(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ReceiveCouponCommand cmd) {
        return Result.success(receiveAppService.receive(idempotencyKey, cmd));
    }

    @Operation(summary = "我的优惠券列表")
    @GetMapping
    public Result<PageResult<UserCouponResp>> myCoupons(@RequestParam(required = false) Integer status,
                                                        @RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return Result.success(queryAppService.pageMyCoupons(status, page, size));
    }

    @Operation(summary = "我的优惠券详情")
    @GetMapping("/{couponCode}")
    public Result<UserCouponDetailResp> detail(@PathVariable String couponCode) {
        return Result.success(queryAppService.detail(couponCode));
    }
}
