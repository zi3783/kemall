package com.kemall.marketing.coupon.application.command;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 撤销用户优惠券命令。
 */
@Data
public class RevokeCouponCommand {

    @NotBlank(message = "撤销原因不能为空")
    @Size(max = 255, message = "撤销原因长度不能超过255")
    private String revokeReason;
}
