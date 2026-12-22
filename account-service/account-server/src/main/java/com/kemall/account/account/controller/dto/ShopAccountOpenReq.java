package com.kemall.account.account.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 店铺端开户请求。
 *
 * <p>ownerType 缺省为 2（店铺）：为当前店铺开立店铺账户（ownerId 取当前店铺 ID）；
 * 传 1（用户）时必须同时传 ownerId，为店铺内的指定用户开立账户。</p>
 */
public record ShopAccountOpenReq(

        @Schema(description = "归属类型：1用户 2店铺（缺省 2）")
        Integer ownerType,

        @Schema(description = "归属主体 ID（ownerType=1 时必填，即用户 ID）")
        Long ownerId,

        @Schema(description = "账户类型：1余额 2保证金 3结算", requiredMode = Schema.RequiredMode.REQUIRED)
        Integer accountType,

        @Schema(description = "币种（ISO 4217 三位大写，如 CNY）", requiredMode = Schema.RequiredMode.REQUIRED)
        String currency
) {
}
