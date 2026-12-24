package com.kemall.marketing.activity.application.dto;

import lombok.Data;

/**
 * 适用范围响应。
 */
@Data
public class ScopeResp {

    private Long scopeId;

    private Integer scopeType;

    private Long targetId;

    private boolean include;
}
