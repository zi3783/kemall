package com.kemall.marketing.activity.application.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 活动详情响应（含当前发布版本的规则与范围）。
 */
@Data
public class ActivityDetailResp {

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

    private LocalDateTime updatedAt;

    /** 当前发布版本的规则列表（若未发布则为空） */
    private java.util.List<RuleResp> rules;
}
