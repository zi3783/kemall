package com.kemall.marketing.activity.application.dto;

import lombok.Data;

import java.util.List;

/**
 * 规则预览校验结果。
 */
@Data
public class RulePreviewResp {

    /** 是否通过校验 */
    private boolean valid;

    /** 失败原因列表（valid=false 时填充） */
    private List<String> errors;

    /** 规则数量 */
    private int ruleCount;
}
