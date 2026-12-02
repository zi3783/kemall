package com.kemall.product.api.dto.spu;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改 SPU 请求（SPU 编码不可修改；上架中仅允许修改名称/副标题/描述/详情）。
 */
@Data
public class UpdateSpuRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "商品名称不能为空")
    @Size(max = 256, message = "商品名称最长 256 个字符")
    private String spuName;

    @Size(max = 512, message = "商品副标题最长 512 个字符")
    private String subtitle;

    private String description;

    private String detailContent;

    /** 上架中不允许变更品牌 */
    private Long brandId;

    /** 乐观锁版本号，必填 */
    @NotNull(message = "版本号不能为空")
    private Integer version;
}
