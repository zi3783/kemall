package com.kemall.cart.cart.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.cart.cart.infrastructure.persistence.entity.CartPO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 购物车主表 Mapper。
 */
@Mapper
public interface CartMapper extends BaseMapper<CartPO> {

    /**
     * 幂等插入：已存在同作用域购物车时不报错、不修改数据。
     */
    @Insert("""
            INSERT INTO cart (id, cart_no, tenant_id, shop_id, user_id, currency, status, version)
            VALUES (#{id}, #{cartNo}, #{tenantId}, #{shopId}, #{userId}, #{currency}, #{status}, #{version})
            ON DUPLICATE KEY UPDATE id = id
            """)
    int insertIgnore(@Param("id") Long id,
                     @Param("cartNo") String cartNo,
                     @Param("tenantId") Long tenantId,
                     @Param("shopId") Long shopId,
                     @Param("userId") Long userId,
                     @Param("currency") String currency,
                     @Param("status") Integer status,
                     @Param("version") Long version);

    /**
     * 按作用域加行锁读取，用于并发创建后的回查。
     */
    @Select("""
            SELECT * FROM cart
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND user_id = #{userId}
              AND currency = #{currency}
            FOR UPDATE
            """)
    CartPO selectByScopeForUpdate(@Param("tenantId") Long tenantId,
                                  @Param("shopId") Long shopId,
                                  @Param("userId") Long userId,
                                  @Param("currency") String currency);
}
