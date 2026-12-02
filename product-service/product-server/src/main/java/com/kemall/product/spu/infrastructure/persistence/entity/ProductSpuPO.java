package com.kemall.product.spu.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * SPU 持久化对象（product_spu）。
 *
 * <p>乐观锁由仓储层手动实现（common-data 未注册 OptimisticLockerInnerInterceptor）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("product_spu")
public class ProductSpuPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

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

    @TableLogic
    private Integer deleted;
}
