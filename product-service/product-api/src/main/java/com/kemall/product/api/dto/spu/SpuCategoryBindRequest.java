package com.kemall.product.api.dto.spu;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * SPU 分类关联批量保存请求（整体覆盖）。
 */
@Data
public class SpuCategoryBindRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 平台标准分类，必须恰好一个 */
    @NotNull(message = "平台分类不能为空")
    private Long platformCategoryId;

    /** 商家分类，可为空，最多 20 个 */
    @Size(max = 20, message = "商家分类最多 20 个")
    private List<Long> shopCategoryIds;
}
