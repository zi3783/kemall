package com.kemall.marketing.coupon.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.marketing.coupon.application.command.CreateCouponTemplateCommand;
import com.kemall.marketing.coupon.application.command.SaveCouponScopeCommand;
import com.kemall.marketing.coupon.application.command.UpdateCouponTemplateCommand;
import com.kemall.marketing.coupon.application.dto.CouponTemplateDetailResp;
import com.kemall.marketing.coupon.application.dto.CouponTemplateResp;
import com.kemall.marketing.coupon.application.service.CouponTemplateAppService;
import com.kemall.marketing.coupon.domain.model.CouponTemplateStatus;
import com.kemall.marketing.coupon.domain.model.CouponType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 优惠券模板接口（同时支持租户级与店铺级，作用域由登录上下文自动判定）。
 */
@Tag(name = "优惠券模板")
@RestController
@RequestMapping("/v1/marketing/shop/coupons/templates")
@RequiredArgsConstructor
public class CouponTemplateController {

    private final CouponTemplateAppService appService;

    @Operation(summary = "创建优惠券模板（DRAFT）")
    @PostMapping
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:create', 'marketing:shop:coupon:create')")
    public Result<CouponTemplateResp> create(@Valid @RequestBody CreateCouponTemplateCommand cmd) {
        return Result.success(appService.create(cmd));
    }

    @Operation(summary = "编辑优惠券模板（仅 DRAFT）")
    @PutMapping("/{templateNo}")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:update', 'marketing:shop:coupon:update')")
    public Result<CouponTemplateResp> update(@PathVariable String templateNo,
                                             @Valid @RequestBody UpdateCouponTemplateCommand cmd) {
        return Result.success(appService.update(templateNo, cmd));
    }

    @Operation(summary = "配置商品适用范围（全量覆盖，仅 DRAFT）")
    @PostMapping("/{templateNo}/scopes")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:update', 'marketing:shop:coupon:update')")
    public Result<Void> saveScope(@PathVariable String templateNo,
                                  @Valid @RequestBody SaveCouponScopeCommand cmd) {
        appService.saveScope(templateNo, cmd);
        return Result.success();
    }

    @Operation(summary = "上架优惠券模板（DRAFT/PAUSED → ACTIVE）")
    @PostMapping("/{templateNo}/enable")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:publish', 'marketing:shop:coupon:publish')")
    public Result<CouponTemplateResp> enable(@PathVariable String templateNo) {
        return Result.success(appService.enable(templateNo));
    }

    @Operation(summary = "下架优惠券模板（ACTIVE → PAUSED）")
    @PostMapping("/{templateNo}/disable")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:publish', 'marketing:shop:coupon:publish')")
    public Result<CouponTemplateResp> disable(@PathVariable String templateNo) {
        return Result.success(appService.disable(templateNo));
    }

    @Operation(summary = "结束优惠券模板")
    @PostMapping("/{templateNo}/end")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:publish', 'marketing:shop:coupon:publish')")
    public Result<CouponTemplateResp> end(@PathVariable String templateNo) {
        return Result.success(appService.end(templateNo));
    }

    @Operation(summary = "取消优惠券模板")
    @PostMapping("/{templateNo}/cancel")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:publish', 'marketing:shop:coupon:publish')")
    public Result<CouponTemplateResp> cancel(@PathVariable String templateNo) {
        return Result.success(appService.cancel(templateNo));
    }

    @Operation(summary = "优惠券模板分页列表")
    @GetMapping
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:query', 'marketing:shop:coupon:query')")
    public Result<PageResult<CouponTemplateResp>> page(@RequestParam(required = false) Integer couponType,
                                                       @RequestParam(required = false) Integer status,
                                                       @RequestParam(required = false) String templateName,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        CouponType type = couponType == null ? null : CouponType.fromCode(couponType);
        CouponTemplateStatus st = status == null ? null : CouponTemplateStatus.fromCode(status);
        return Result.success(appService.page(type, st, templateName, page, size));
    }

    @Operation(summary = "优惠券模板详情（含适用范围）")
    @GetMapping("/{templateNo}")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:coupon:query', 'marketing:shop:coupon:query')")
    public Result<CouponTemplateDetailResp> detail(@PathVariable String templateNo) {
        return Result.success(appService.detail(templateNo));
    }
}
