package com.kemall.cart.cartquery.infrastructure.persistence.mapper;

import com.kemall.cart.cartquery.infrastructure.persistence.entity.CartItemViewPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 购物车只读查询 Mapper。
 *
 * <p>读侧直接 join cart + cart_item，不加载聚合；只返回未删除明细。</p>
 */
@Mapper
public interface CartQueryMapper {

    @Select("""
            SELECT c.id              AS cart_id,
                   c.cart_no         AS cart_no,
                   c.tenant_id       AS tenant_id,
                   c.shop_id         AS shop_id,
                   c.currency        AS currency,
                   c.status          AS cart_status,
                   c.updated_at      AS cart_updated_at,
                   i.id              AS item_id,
                   i.spu_id          AS spu_id,
                   i.sku_id          AS sku_id,
                   i.product_name    AS product_name,
                   i.sku_name        AS sku_name,
                   i.sku_spec_json   AS sku_spec_json,
                   i.main_image      AS main_image,
                   i.quantity        AS quantity,
                   i.selected        AS selected,
                   i.valid_status    AS valid_status,
                   i.invalid_reason  AS invalid_reason,
                   i.price_snapshot  AS price_snapshot,
                   i.currency        AS item_currency,
                   i.price_snapshot_at AS price_snapshot_at,
                   i.created_at      AS item_created_at
            FROM cart c
            JOIN cart_item i ON i.cart_id = c.id AND i.deleted = 0
            WHERE c.user_id = #{userId}
            ORDER BY c.updated_at DESC, c.id DESC, i.id ASC
            """)
    List<CartItemViewPO> selectByUser(@Param("userId") long userId);

    @Select("""
            SELECT c.id              AS cart_id,
                   c.cart_no         AS cart_no,
                   c.tenant_id       AS tenant_id,
                   c.shop_id         AS shop_id,
                   c.currency        AS currency,
                   c.status          AS cart_status,
                   c.updated_at      AS cart_updated_at,
                   i.id              AS item_id,
                   i.spu_id          AS spu_id,
                   i.sku_id          AS sku_id,
                   i.product_name    AS product_name,
                   i.sku_name        AS sku_name,
                   i.sku_spec_json   AS sku_spec_json,
                   i.main_image      AS main_image,
                   i.quantity        AS quantity,
                   i.selected        AS selected,
                   i.valid_status    AS valid_status,
                   i.invalid_reason  AS invalid_reason,
                   i.price_snapshot  AS price_snapshot,
                   i.currency        AS item_currency,
                   i.price_snapshot_at AS price_snapshot_at,
                   i.created_at      AS item_created_at
            FROM cart c
            JOIN cart_item i ON i.cart_id = c.id AND i.deleted = 0
            WHERE c.user_id = #{userId}
              AND c.tenant_id = #{tenantId}
              AND c.shop_id = #{shopId}
              AND c.currency = #{currency}
            ORDER BY i.id ASC
            """)
    List<CartItemViewPO> selectByScope(@Param("userId") long userId,
                                       @Param("tenantId") long tenantId,
                                       @Param("shopId") long shopId,
                                       @Param("currency") String currency);
}
