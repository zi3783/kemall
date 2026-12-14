package com.kemall.trace.order.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trace.order.infrastructure.persistence.entity.TradeOrderItemPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 订单商品明细 Mapper。
 */
@Mapper
public interface TradeOrderItemMapper extends BaseMapper<TradeOrderItemPO> {

    /**
     * 批量按订单查询（避免 N+1），按 id 升序。
     */
    @Select("""
            <script>
            SELECT * FROM trade_order_item
            WHERE tenant_id = #{tenantId}
              AND order_id IN
              <foreach collection="orderIds" item="orderId" open="(" separator="," close=")">
                  #{orderId}
              </foreach>
            ORDER BY id ASC
            </script>
            """)
    List<TradeOrderItemPO> selectByOrderIds(@Param("tenantId") long tenantId,
                                            @Param("orderIds") Collection<Long> orderIds);
}
