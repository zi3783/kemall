package com.kemall.cart.cartitem.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.cart.cartitem.infrastructure.persistence.entity.CartItemPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 购物车明细 Mapper。
 */
@Mapper
public interface CartItemMapper extends BaseMapper<CartItemPO> {

    /**
     * 绕过 @TableLogic 查询，用于软删复活场景：同一 cart+sku 存在已删除记录时复活。
     */
    @Select("""
            SELECT * FROM cart_item
            WHERE cart_id = #{cartId} AND sku_id = #{skuId}
            LIMIT 1
            """)
    CartItemPO selectBySkuIncludeDeleted(@Param("cartId") Long cartId,
                                          @Param("skuId") Long skuId);
}
