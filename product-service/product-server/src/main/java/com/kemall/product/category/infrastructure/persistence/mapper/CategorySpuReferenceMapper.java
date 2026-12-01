package com.kemall.product.category.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 分类-商品引用查询 Mapper（跨 product_spu_category）。
 */
@Mapper
public interface CategorySpuReferenceMapper {

    /** 统计引用该分类的 SPU 关联记录数（含已下架/草稿商品，不区分逻辑删除）。 */
    @Select("SELECT COUNT(1) FROM product_spu_category WHERE category_id = #{categoryId}")
    long countByCategoryId(@Param("categoryId") Long categoryId);
}
