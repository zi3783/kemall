package com.kemall.account.outbox.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 投递失败消息分页响应。
 */
public record OutboxFailedPageResp(

        @Schema(description = "总条数")
        long total,

        @Schema(description = "页码（1 起）")
        long page,

        @Schema(description = "页大小")
        int size,

        @Schema(description = "失败消息列表（id 倒序）")
        List<OutboxMessageResp> items
) {
}
