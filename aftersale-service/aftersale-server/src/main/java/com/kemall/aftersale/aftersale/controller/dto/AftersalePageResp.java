package com.kemall.aftersale.aftersale.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后分页响应（列表摘要复用订单视图）。
 */
public record AftersalePageResp(

        @Schema(description = "总条数")
        long total,

        @Schema(description = "页码（1 起）")
        long page,

        @Schema(description = "页大小")
        int size,

        @Schema(description = "售后单摘要（复用订单视图）")
        List<AftersaleApplyResp> items
) {

    /**
     * 售后操作日志条目。
     */
    public record LogItem(

            @Schema(description = "日志 ID")
            Long id,

            @Schema(description = "迁移前状态")
            Integer fromStatus,

            @Schema(description = "迁移后状态")
            Integer toStatus,

            @Schema(description = "操作类型（APPLY/AUDIT/CREATE_RETURN/...）")
            String operationType,

            @Schema(description = "操作者类型：1消费者 2商家员工 3平台管理员 4系统")
            Integer operatorType,

            @Schema(description = "操作者 ID")
            Long operatorId,

            @Schema(description = "操作说明")
            String remark,

            @Schema(description = "操作时间")
            LocalDateTime createdAt
    ) {
    }
}
