package com.kemall.product.media.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 商品媒体持久化对象（product_media，仅 created_at，无 updated_at）。
 */
@Data
@TableName("product_media")
public class ProductMediaPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private Long skuId;

    /** 1=image，2=video */
    private Integer mediaType;

    /** 1=main，2=gallery，3=detail，4=sku */
    private Integer mediaUsage;

    private String mediaUrl;

    private String thumbnailUrl;

    private Integer sortNo;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createdAt;
}
