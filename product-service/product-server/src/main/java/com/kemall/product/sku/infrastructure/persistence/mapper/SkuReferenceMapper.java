package com.kemall.product.sku.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * SKU 子域只读/级联 Mapper（SPU 归属、规格组合唯一性、规格绑定清理）。
 */
@Mapper
public interface SkuReferenceMapper {

    /** 读取 SPU 上架状态；不存在返回 null。 */
    @Select("""
            SELECT product_status FROM product_spu
            WHERE id = #{spuId} AND tenant_id = #{tenantId} AND shop_id = #{shopId} AND deleted = 0
            """)
    Integer selectSpuStatus(@Param("tenantId") long tenantId,
                            @Param("shopId") long shopId,
                            @Param("spuId") Long spuId);

    /** 统计同一 SPU 下 spec_hash 冲突的 SKU 数。 */
    @Select("""
            SELECT COUNT(1) FROM product_sku
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId}
              AND spec_hash = #{specHash} AND deleted = 0
            """)
    long countBySpecHash(@Param("tenantId") long tenantId,
                         @Param("shopId") long shopId,
                         @Param("spuId") Long spuId,
                         @Param("specHash") String specHash);

    /** 统计同一 SPU 下 spec_hash 冲突的其他 SKU 数（排除自身）。 */
    @Select("""
            SELECT COUNT(1) FROM product_sku
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId}
              AND spec_hash = #{specHash} AND deleted = 0 AND id <> #{excludeSkuId}
            """)
    long countBySpecHashExcluding(@Param("tenantId") long tenantId,
                                  @Param("shopId") long shopId,
                                  @Param("spuId") Long spuId,
                                  @Param("specHash") String specHash,
                                  @Param("excludeSkuId") Long excludeSkuId);

    /** 删除 SKU 的规格绑定记录（SKU 删除时级联）。 */
    @Delete("""
            DELETE FROM product_sku_specification
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND sku_id = #{skuId}
            """)
    int deleteSpecBindings(@Param("tenantId") long tenantId,
                           @Param("shopId") long shopId,
                           @Param("skuId") Long skuId);
}
