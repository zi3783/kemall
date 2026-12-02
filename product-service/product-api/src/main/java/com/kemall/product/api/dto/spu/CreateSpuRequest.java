package com.kemall.product.api.dto.spu;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 新增 SPU 请求（初始为草稿状态）。
 */
@Data
public class CreateSpuRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "SPU 编码不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_-]{1,64}$",
            message = "SPU 编码只能包含字母、数字、下划线和中划线，长度 1-64")
    private String spuCode;

    @NotBlank(message = "商品名称不能为空")
    @Size(max = 256, message = "商品名称最长 256 个字符")
    private String spuName;

    @Size(max = 512, message = "商品副标题最长 512 个字符")
    private String subtitle;

    private String description;

    private String detailContent;

    /** 可空；非空时校验品牌可用性 */
    private Long brandId;
}
