package com.kemall.cart.cartitem.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.cart.cartitem.infrastructure.persistence.entity.CartItemPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 购物车明细 Mapper。
 */
@Mapper
public interface CartItemMapper extends BaseMapper<CartItemPO> {
}
