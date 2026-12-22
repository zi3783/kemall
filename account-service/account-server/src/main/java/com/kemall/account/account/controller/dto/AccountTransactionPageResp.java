package com.kemall.account.account.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 资金流水分页响应。
 */
public record AccountTransactionPageResp(

        @Schema(description = "总条数")
        long total,

        @Schema(description = "页码（1 起）")
        long page,

        @Schema(description = "页大小")
        int size,

        @Schema(description = "流水列表（发生时间倒序）")
        List<AccountTransactionResp> items
) {
}
