package com.kemall.trace.order.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trace.order.infrastructure.persistence.entity.OrderDiscountPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 订单优惠分摊 Mapper。
 */
@Mapper
public interface OrderDiscountMapper extends BaseMapper<OrderDiscountPO> {

    @Select("""
            <script>
            SELECT * FROM order_discount
            WHERE tenant_id = #{tenantId}
              AND order_id IN
              <foreach collection="orderIds" item="orderId" open="(" separator="," close=")">
                  #{orderId}
              </foreach>
            ORDER BY id ASC
            </script>
            """)
    List<OrderDiscountPO> selectByOrderIds(@Param("tenantId") long tenantId,
                                           @Param("orderIds") Collection<Long> orderIds);
}
