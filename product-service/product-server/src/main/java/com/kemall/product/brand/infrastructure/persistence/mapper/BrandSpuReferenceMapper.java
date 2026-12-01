package com.kemall.product.brand.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 品牌-商品引用查询 Mapper（跨 product_spu）。
 */
@Mapper
public interface BrandSpuReferenceMapper {

    /** 统计引用该品牌的未删除 SPU 数量。 */
    @Select("SELECT COUNT(1) FROM product_spu WHERE brand_id = #{brandId} AND deleted = 0")
    long countByBrandId(@Param("brandId") Long brandId);
}
