package com.kemall.trade.order.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trade.order.infrastructure.persistence.entity.OrderReceiverPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 订单收货地址快照 Mapper。
 */
@Mapper
public interface OrderReceiverMapper extends BaseMapper<OrderReceiverPO> {

    @Select("""
            SELECT * FROM order_receiver
            WHERE tenant_id = #{tenantId} AND order_id = #{orderId} AND deleted = 0
            """)
    OrderReceiverPO selectByOrderId(@Param("tenantId") long tenantId, @Param("orderId") long orderId);
}
