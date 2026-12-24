package com.kemall.marketing.activity.application.command;

import com.kemall.marketing.activity.domain.model.IncludeFlag;
import com.kemall.marketing.activity.domain.model.ScopeType;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 单条适用范围保存项。
 */
@Data
public class ScopeItem {

    @NotNull(message = "范围类型不能为空")
    private ScopeType scopeType;

    /** 目标 ID：ALL_PRODUCTS 时为 0；商品/分类/品牌时为对应 ID */
    private Long targetId;

    @NotNull(message = "包含/排除标志不能为空")
    private IncludeFlag includeFlag;
}
