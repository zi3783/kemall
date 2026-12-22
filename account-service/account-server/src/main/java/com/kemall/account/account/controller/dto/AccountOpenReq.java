package com.kemall.account.account.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 开户请求（消费者 / 租户 / 平台）。
 *
 * <p>归属主体与作用域由接口路径决定：消费者固定 USER + 当前用户，租户固定 TENANT +
 * 当前租户，平台固定 PLATFORM + ownerId=0。</p>
 */
public record AccountOpenReq(

        @Schema(description = "账户类型：1余额 2保证金 3结算", requiredMode = Schema.RequiredMode.REQUIRED)
        Integer accountType,

        @Schema(description = "币种（ISO 4217 三位大写，如 CNY）", requiredMode = Schema.RequiredMode.REQUIRED)
        String currency
) {
}
