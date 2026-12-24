package com.kemall.marketing.activity.application.command;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 保存适用范围命令（全量覆盖指定规则的所有范围）。
 */
@Data
public class SaveScopeCommand {

    @NotEmpty(message = "范围列表不能为空")
    private List<ScopeItem> scopes;
}
