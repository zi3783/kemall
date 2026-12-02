package com.kemall.product.api.dto.media;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改商品媒体请求（skuId 不可修改，换绑请删除后重建）。
 */
@Data
public class UpdateMediaRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 1=图片，2=视频；为空表示不修改 */
    private Integer mediaType;

    /** 1=主图，2=轮播图，3=详情，4=SKU 媒体；为空表示不修改 */
    private Integer mediaUsage;

    /** 为空表示不修改 */
    @Size(max = 1024, message = "媒体 URL 最长 1024 个字符")
    private String mediaUrl;

    /** 为空表示不修改；传空串表示清除缩略图 */
    @Size(max = 1024, message = "缩略图 URL 最长 1024 个字符")
    private String thumbnailUrl;

    /** 为空表示不修改 */
    private Integer sortNo;
}
