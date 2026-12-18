package com.kemall.trade.order.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trade.order.infrastructure.persistence.entity.OrderPaymentRecordPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 订单支付关联记录 Mapper。
 */
@Mapper
public interface OrderPaymentRecordMapper extends BaseMapper<OrderPaymentRecordPO> {

    @Select("""
            <script>
            SELECT * FROM order_payment_record
            WHERE tenant_id = #{tenantId}
              AND order_id IN
              <foreach collection="orderIds" item="orderId" open="(" separator="," close=")">
                  #{orderId}
              </foreach>
            ORDER BY id ASC
            </script>
            """)
    List<OrderPaymentRecordPO> selectByOrderIds(@Param("tenantId") long tenantId,
                                                @Param("orderIds") Collection<Long> orderIds);
}
