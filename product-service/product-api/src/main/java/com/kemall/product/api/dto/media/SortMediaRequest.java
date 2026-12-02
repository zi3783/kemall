package com.kemall.product.api.dto.media;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 媒体批量排序请求。
 */
@Data
public class SortMediaRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @Valid
    @NotEmpty(message = "排序项不能为空")
    @Size(max = 200, message = "单次最多调整 200 条媒体")
    private List<SortMediaItem> items;
}
