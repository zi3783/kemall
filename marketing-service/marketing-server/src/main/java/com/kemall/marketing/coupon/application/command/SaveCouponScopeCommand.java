package com.kemall.marketing.coupon.application.command;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 保存优惠券适用范围命令（全量覆盖）。
 */
@Data
public class SaveCouponScopeCommand {

    @NotEmpty(message = "适用范围不能为空")
    private List<CouponScopeItem> scopes;
}
