package com.kemall.marketing.activity.application.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 活动列表项响应。
 */
@Data
public class ActivityResp {

    private Long id;

    private String activityNo;

    private String activityName;

    private Integer activityType;

    private Integer ruleVersion;

    private LocalDateTime startAt;

    private LocalDateTime endAt;

    private boolean stackable;

    private Integer status;

    private String description;

    private LocalDateTime createdAt;
}
