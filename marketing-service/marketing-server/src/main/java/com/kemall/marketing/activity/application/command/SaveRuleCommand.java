package com.kemall.marketing.activity.application.command;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 保存规则命令（全量覆盖当前 DRAFT 版本的所有规则）。
 *
 * <p>若活动已发布且当前无 DRAFT 版本，自动新建版本；可选 copyFromVersion 从旧版本复制规则作为起点。</p>
 */
@Data
public class SaveRuleCommand {

    /** 从哪个已发布版本复制规则，可选；不传则保存全新规则 */
    private Integer copyFromVersion;

    @NotEmpty(message = "规则列表不能为空")
    private List<RuleItem> rules;
}
