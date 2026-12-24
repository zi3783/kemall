package com.kemall.marketing.coupon.application.command;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 领取优惠券命令（一次一张）。
 */
@Data
public class ReceiveCouponCommand {

    @NotBlank(message = "优惠券模板编号不能为空")
    @Size(max = 64, message = "优惠券模板编号长度不能超过64")
    private String templateNo;
}
