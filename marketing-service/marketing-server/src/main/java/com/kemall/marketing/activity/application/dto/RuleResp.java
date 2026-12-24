package com.kemall.marketing.activity.application.dto;

import lombok.Data;

import java.util.List;

/**
 * 规则响应（含适用范围）。
 */
@Data
public class RuleResp {

    private Long ruleId;

    private Integer ruleType;

    private long thresholdAmount;

    private long discountAmount;

    private int discountRate;

    private long maxDiscountAmount;

    private int priority;

    private List<ScopeResp> scopes;
}
