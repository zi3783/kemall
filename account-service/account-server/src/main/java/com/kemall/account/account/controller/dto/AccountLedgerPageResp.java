package com.kemall.account.account.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 账本明细分页响应。
 */
public record AccountLedgerPageResp(

        @Schema(description = "总条数")
        long total,

        @Schema(description = "页码（1 起）")
        long page,

        @Schema(description = "页大小")
        int size,

        @Schema(description = "账本列表（记账时间倒序）")
        List<AccountLedgerResp> items
) {
}
