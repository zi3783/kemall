package com.kemall.product.api.dto.spu;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * SPU 信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpuInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String spuCode;

    private String spuName;

    private String subtitle;

    private Long brandId;

    private String mainImage;

    private String description;

    private String detailContent;

    /** 0=草稿，1=上架，2=下架 */
    private Integer productStatus;

    private Integer version;

    private LocalDateTime publishedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
