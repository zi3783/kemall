package com.kemall.product.sync.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;

/**
 * 商品同步版本写入 Mapper。
 *
 * <p>全部使用 INSERT ... ON DUPLICATE KEY UPDATE，保证并发下版本单调递增。</p>
 */
@Mapper
public interface ProductSyncVersionMapper {

    @Insert("""
            INSERT INTO product_sync_version (spu_id, tenant_id, shop_id, version)
            VALUES (#{spuId}, #{tenantId}, #{shopId}, 1)
            ON DUPLICATE KEY UPDATE version = version + 1,
                                    updated_at = CURRENT_TIMESTAMP(3)
            """)
    int bump(@Param("tenantId") long tenantId,
             @Param("shopId") long shopId,
             @Param("spuId") Long spuId);

    @Insert("""
            <script>
            INSERT INTO product_sync_version (spu_id, tenant_id, shop_id, version)
            VALUES
            <foreach collection="spuIds" item="spuId" separator=",">
                (#{spuId}, #{tenantId}, #{shopId}, 1)
            </foreach>
            ON DUPLICATE KEY UPDATE version = version + 1,
                                    updated_at = CURRENT_TIMESTAMP(3)
            </script>
            """)
    int bumpAll(@Param("tenantId") long tenantId,
                @Param("shopId") long shopId,
                @Param("spuIds") Collection<Long> spuIds);

    @Insert("""
            INSERT INTO product_sync_version (spu_id, tenant_id, shop_id, version)
            SELECT id, tenant_id, shop_id, 1 FROM product_spu
            WHERE brand_id = #{brandId} AND deleted = 0
            ON DUPLICATE KEY UPDATE version = version + 1,
                                    updated_at = CURRENT_TIMESTAMP(3)
            """)
    int bumpByBrand(@Param("brandId") Long brandId);

    @Insert("""
            INSERT INTO product_sync_version (spu_id, tenant_id, shop_id, version)
            SELECT DISTINCT s.id, s.tenant_id, s.shop_id, 1
            FROM product_spu s
            JOIN product_spu_category c ON c.spu_id = s.id
            WHERE c.category_id = #{categoryId} AND s.deleted = 0
            ON DUPLICATE KEY UPDATE version = version + 1,
                                    updated_at = CURRENT_TIMESTAMP(3)
            """)
    int bumpByCategory(@Param("categoryId") Long categoryId);

    @Insert("""
            INSERT INTO product_sync_version (spu_id, tenant_id, shop_id, version)
            SELECT DISTINCT s.id, s.tenant_id, s.shop_id, 1
            FROM product_spu s
            JOIN product_spu_attribute_value v ON v.spu_id = s.id
            WHERE v.attribute_id = #{attributeId} AND s.deleted = 0
            ON DUPLICATE KEY UPDATE version = version + 1,
                                    updated_at = CURRENT_TIMESTAMP(3)
            """)
    int bumpByAttribute(@Param("attributeId") Long attributeId);
}
