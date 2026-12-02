package com.kemall.product.specification.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * SPU / SKU 只读与规格字段写入 Mapper。
 */
@Mapper
public interface SkuSpecReferenceMapper {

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

    /** 统计同一 SPU 下 spec_hash 冲突的其他 SKU 数量。 */
    @Select("""
            SELECT COUNT(1) FROM product_sku
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND spu_id = #{spuId}
              AND spec_hash = #{specHash} AND deleted = 0
              AND (#{excludeSkuId} IS NULL OR id <> #{excludeSkuId})
            """)
    long countSkuBySpecHash(@Param("tenantId") long tenantId,
                            @Param("shopId") long shopId,
                            @Param("spuId") Long spuId,
                            @Param("specHash") String specHash,
                            @Param("excludeSkuId") Long excludeSkuId);

    /** 读取 SKU 的规格快照。 */
    @Select("""
            SELECT spec_json AS specJson, spec_hash AS specHash
            FROM product_sku
            WHERE id = #{skuId} AND tenant_id = #{tenantId} AND shop_id = #{shopId} AND deleted = 0
            """)
    SkuSpecSnapshot selectSkuSpec(@Param("tenantId") long tenantId,
                                  @Param("shopId") long shopId,
                                  @Param("skuId") Long skuId);

    /** 回写 SKU 的规格 JSON 与哈希。 */
    @Update("""
            UPDATE product_sku
            SET spec_json = #{specJson}, spec_hash = #{specHash}, updated_at = NOW()
            WHERE id = #{skuId} AND tenant_id = #{tenantId} AND shop_id = #{shopId} AND deleted = 0
            """)
    int updateSkuSpec(@Param("tenantId") long tenantId,
                      @Param("shopId") long shopId,
                      @Param("skuId") Long skuId,
                      @Param("specJson") String specJson,
                      @Param("specHash") String specHash);
}
