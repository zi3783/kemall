package com.kemall.product.attribute.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * SPU 相关只读查询 Mapper（跨 product_spu / product_spu_category / product_spu_attribute_value）。
 */
@Mapper
public interface SpuAttributeReferenceMapper {

    /** 校验 SPU 存在且属于当前租户/店铺（未删除）。 */
    @Select("""
            SELECT COUNT(1) FROM product_spu
            WHERE id = #{spuId} AND tenant_id = #{tenantId} AND shop_id = #{shopId} AND deleted = 0
            """)
    long countSpu(@Param("tenantId") long tenantId,
                  @Param("shopId") long shopId,
                  @Param("spuId") Long spuId);

    /** 读取 SPU 上架状态（0=草稿，1=上架，2=下架）。 */
    @Select("""
            SELECT product_status FROM product_spu
            WHERE id = #{spuId} AND tenant_id = #{tenantId} AND shop_id = #{shopId} AND deleted = 0
            """)
    Integer selectSpuStatus(@Param("tenantId") long tenantId,
                            @Param("shopId") long shopId,
                            @Param("spuId") Long spuId);

    /** 查询 SPU 绑定的店铺分类 ID（属性模板挂在店铺分类上）。 */
    @Select("""
            SELECT category_id FROM product_spu_category
            WHERE spu_id = #{spuId} AND tenant_id = #{tenantId} AND shop_id = #{shopId}
              AND category_type = 2
            """)
    List<Long> findShopCategoryIds(@Param("tenantId") long tenantId,
                                   @Param("shopId") long shopId,
                                   @Param("spuId") Long spuId);

    /** 统计某属性被分类模板引用次数。 */
    @Select("SELECT COUNT(1) FROM product_category_attribute WHERE attribute_id = #{attributeId}")
    long countCategoryLinks(@Param("attributeId") Long attributeId);

    /** 统计某属性被 SPU 使用的记录数。 */
    @Select("SELECT COUNT(1) FROM product_spu_attribute_value WHERE attribute_id = #{attributeId}")
    long countAttributeValues(@Param("attributeId") Long attributeId);
}
