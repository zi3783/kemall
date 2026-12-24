package com.kemall.marketing.activity.application.command;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 编辑活动基础信息命令（仅 DRAFT 状态可调用）。
 */
@Data
public class UpdateActivityCommand {

    @NotBlank(message = "活动名称不能为空")
    private String activityName;

    @NotNull(message = "活动开始时间不能为空")
    private LocalDateTime startAt;

    @NotNull(message = "活动结束时间不能为空")
    private LocalDateTime endAt;

    private boolean stackable;

    private String description;
}
