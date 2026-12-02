package com.kemall.product.media.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * SPU / SKU 归属校验 Mapper（媒体模块只读引用）。
 */
@Mapper
public interface MediaReferenceMapper {

    /** 校验 SPU 存在且属于当前租户/店铺（未删除）。 */
    @Select("""
            SELECT COUNT(1) FROM product_spu
            WHERE id = #{spuId} AND tenant_id = #{tenantId} AND shop_id = #{shopId} AND deleted = 0
            """)
    long countSpu(@Param("tenantId") long tenantId,
                  @Param("shopId") long shopId,
                  @Param("spuId") Long spuId);

    /** 校验 SKU 存在且属于当前租户/店铺/SPU（未删除）。 */
    @Select("""
            SELECT COUNT(1) FROM product_sku
            WHERE id = #{skuId} AND tenant_id = #{tenantId} AND shop_id = #{shopId}
              AND spu_id = #{spuId} AND deleted = 0
            """)
    long countSku(@Param("tenantId") long tenantId,
                  @Param("shopId") long shopId,
                  @Param("spuId") Long spuId,
                  @Param("skuId") Long skuId);
}
