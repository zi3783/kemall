package com.kemall.product.api.dto.media;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 新增商品媒体请求。
 */
@Data
public class CreateMediaRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 仅 mediaUsage=4（SKU 媒体）时必填 */
    private Long skuId;

    /** 1=图片，2=视频 */
    @NotNull(message = "媒体类型不能为空")
    private Integer mediaType;

    /** 1=主图，2=轮播图，3=详情，4=SKU 媒体 */
    @NotNull(message = "媒体用途不能为空")
    private Integer mediaUsage;

    @NotBlank(message = "媒体 URL 不能为空")
    @Size(max = 1024, message = "媒体 URL 最长 1024 个字符")
    private String mediaUrl;

    @Size(max = 1024, message = "缩略图 URL 最长 1024 个字符")
    private String thumbnailUrl;

    private Integer sortNo;
}
