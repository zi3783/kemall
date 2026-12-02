package com.kemall.product.api.dto.media;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 媒体排序项。
 */
@Data
public class SortMediaItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "媒体 ID 不能为空")
    private Long id;

    @NotNull(message = "排序值不能为空")
    @Min(value = 0, message = "排序值不能为负数")
    private Integer sortNo;
}
