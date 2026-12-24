package com.kemall.marketing.activity.application.command;

import com.kemall.marketing.activity.domain.model.ActivityType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 创建活动命令。
 */
@Data
public class CreateActivityCommand {

    @NotBlank(message = "活动名称不能为空")
    private String activityName;

    @NotNull(message = "活动类型不能为空")
    private ActivityType activityType;

    @NotNull(message = "活动开始时间不能为空")
    private LocalDateTime startAt;

    @NotNull(message = "活动结束时间不能为空")
    private LocalDateTime endAt;

    /** 是否允许与其他营销权益叠加 */
    private boolean stackable;

    private String description;
}
