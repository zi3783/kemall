package com.kemall.account.account.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 账户分页响应。
 */
public record AccountPageResp(

        @Schema(description = "总条数")
        long total,

        @Schema(description = "页码（1 起）")
        long page,

        @Schema(description = "页大小")
        int size,

        @Schema(description = "账户列表（created_at 倒序）")
        List<AccountResp> items
) {
}
