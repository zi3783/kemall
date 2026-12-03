package com.kemall.datasync.infrastructure.persistence.mapper;

import com.kemall.datasync.domain.model.SyncRows;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 商品同步源查询（product_db，只读）。
 */
@Mapper
public interface ProductSyncSourceMapper {

    @Select("""
            SELECT spu_id AS spuId, tenant_id AS tenantId, shop_id AS shopId, version
            FROM product_sync_version
            WHERE spu_id = #{spuId}
            """)
    SyncRows.SyncVersion selectVersion(@Param("spuId") long spuId);

    @Select("""
            SELECT id AS spuId, tenant_id AS tenantId, shop_id AS shopId, spu_code AS spuCode,
                   spu_name AS spuName, subtitle, brand_id AS brandId, main_image AS mainImage,
                   product_status AS productStatus, published_at AS publishedAt
            FROM product_spu
            WHERE id = #{spuId} AND deleted = 0
            """)
    SyncRows.SpuBasic selectSpu(@Param("spuId") long spuId);

    @Select("""
            SELECT brand_name FROM product_brand
            WHERE id = #{brandId} AND deleted = 0
            """)
    String selectBrandName(@Param("brandId") Long brandId);

    @Select("""
            SELECT category_id FROM product_spu_category
            WHERE spu_id = #{spuId}
            ORDER BY category_type, sort_no
            """)
    List<Long> selectCategoryIds(@Param("spuId") long spuId);

    @Select("""
            SELECT media_url FROM product_media
            WHERE spu_id = #{spuId} AND media_type = 1 AND media_usage IN (1, 2) AND deleted = 0
            ORDER BY media_usage, sort_no
            """)
    List<String> selectImages(@Param("spuId") long spuId);

    @Select("""
            SELECT COUNT(1) AS skuCount, MIN(sale_price) AS minPrice, MAX(sale_price) AS maxPrice
            FROM product_sku
            WHERE spu_id = #{spuId} AND status = 1 AND deleted = 0
            """)
    SyncRows.PriceAgg selectPriceAgg(@Param("spuId") long spuId);

    @Select("""
            SELECT v.attribute_id AS attributeId, a.attribute_name AS attributeName, v.value_json AS valueJson
            FROM product_spu_attribute_value v
            JOIN product_attribute a ON a.id = v.attribute_id AND a.deleted = 0
            WHERE v.spu_id = #{spuId}
            """)
    List<SyncRows.Attribute> selectAttributes(@Param("spuId") long spuId);

    @Select("""
            SELECT s.id AS specId, s.spec_name AS specName, v.id AS valueId, v.value_name AS valueName
            FROM product_specification s
            LEFT JOIN product_specification_value v ON v.specification_id = s.id
            WHERE s.spu_id = #{spuId}
            ORDER BY s.sort_no, v.sort_no
            """)
    List<SyncRows.Spec> selectSpecs(@Param("spuId") long spuId);

    @Select("""
            SELECT spu_id AS spuId, tenant_id AS tenantId, shop_id AS shopId, version
            FROM product_sync_version
            WHERE spu_id > #{cursor}
            ORDER BY spu_id
            LIMIT #{limit}
            """)
    List<SyncRows.SyncVersion> selectVersionsAfter(@Param("cursor") long cursor,
                                                   @Param("limit") int limit);
}
