package com.kemall.product.spu.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 发布校验只读聚合 Mapper。
 *
 * <p>只读统计 SKU / 媒体 / 规格 / 属性，避免 SPU 子域侵入其他子域的写逻辑。</p>
 */
@Mapper
public interface SpuPublishReferenceMapper {

    /** 未删除 SKU 总数。 */
    @Select("""
            SELECT COUNT(1) FROM product_sku
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId} AND deleted = 0
            """)
    long countSkus(@Param("tenantId") long tenantId, @Param("shopId") long shopId, @Param("spuId") Long spuId);

    /** 启用状态（status=1）SKU 数。 */
    @Select("""
            SELECT COUNT(1) FROM product_sku
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId}
              AND deleted = 0 AND status = 1
            """)
    long countEnabledSkus(@Param("tenantId") long tenantId, @Param("shopId") long shopId, @Param("spuId") Long spuId);

    /** 状态值非法的 SKU 数（正常应为 0）。 */
    @Select("""
            SELECT COUNT(1) FROM product_sku
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId}
              AND deleted = 0 AND status NOT IN (0, 1)
            """)
    long countInvalidStatusSkus(@Param("tenantId") long tenantId, @Param("shopId") long shopId,
                                @Param("spuId") Long spuId);

    /** 售价非法（&lt;=0）的 SKU 数。 */
    @Select("""
            SELECT COUNT(1) FROM product_sku
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId}
              AND deleted = 0 AND sale_price <= 0
            """)
    long countInvalidPriceSkus(@Param("tenantId") long tenantId, @Param("shopId") long shopId,
                               @Param("spuId") Long spuId);

    /** 规格组合重复的 spec_hash 组数（正常应为 0）。 */
    @Select("""
            SELECT COUNT(1) FROM (
                SELECT spec_hash FROM product_sku
                WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId} AND deleted = 0
                GROUP BY spec_hash HAVING COUNT(1) > 1
            ) dup
            """)
    long countDuplicateSpecHash(@Param("tenantId") long tenantId, @Param("shopId") long shopId,
                                @Param("spuId") Long spuId);

    /** 主图数量（media_usage=1）。 */
    @Select("""
            SELECT COUNT(1) FROM product_media
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId}
              AND deleted = 0 AND media_usage = 1
            """)
    long countMainImages(@Param("tenantId") long tenantId, @Param("shopId") long shopId, @Param("spuId") Long spuId);

    /** 详情媒体数量（media_usage=3）。 */
    @Select("""
            SELECT COUNT(1) FROM product_media
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId}
              AND deleted = 0 AND media_usage = 3
            """)
    long countDetailMedia(@Param("tenantId") long tenantId, @Param("shopId") long shopId, @Param("spuId") Long spuId);

    /** 没有任何规格值的规格维度数（正常应为 0）。 */
    @Select("""
            SELECT COUNT(1) FROM product_specification s
            WHERE s.tenant_id = #{tenantId} AND s.shop_id = #{shopId} AND s.spu_id = #{spuId}
              AND NOT EXISTS (
                  SELECT 1 FROM product_specification_value v WHERE v.specification_id = s.id
              )
            """)
    long countEmptySpecAxes(@Param("tenantId") long tenantId, @Param("shopId") long shopId,
                            @Param("spuId") Long spuId);

    /** 未填写的必填属性数（按 SPU 绑定的商家分类模板 + 属性 required=1）。 */
    @Select("""
            SELECT COUNT(1) FROM product_category_attribute ca
            JOIN product_spu_category sc
              ON sc.category_id = ca.category_id AND sc.category_type = 2
            JOIN product_attribute a ON a.id = ca.attribute_id AND a.required = 1 AND a.deleted = 0
            WHERE sc.tenant_id = #{tenantId} AND sc.shop_id = #{shopId} AND sc.spu_id = #{spuId}
              AND NOT EXISTS (
                  SELECT 1 FROM product_spu_attribute_value v
                  WHERE v.spu_id = sc.spu_id AND v.attribute_id = ca.attribute_id
              )
            """)
    long countMissingRequiredAttributes(@Param("tenantId") long tenantId, @Param("shopId") long shopId,
                                        @Param("spuId") Long spuId);

    /** 取值为空的属性值数（正常应为 0；写入时已做类型校验）。 */
    @Select("""
            SELECT COUNT(1) FROM product_spu_attribute_value v
            WHERE v.tenant_id = #{tenantId} AND v.shop_id = #{shopId} AND v.spu_id = #{spuId}
              AND (v.value_json IS NULL OR CAST(v.value_json AS CHAR) IN ('', 'null'))
            """)
    long countEmptyAttributeValues(@Param("tenantId") long tenantId, @Param("shopId") long shopId,
                                   @Param("spuId") Long spuId);
}
