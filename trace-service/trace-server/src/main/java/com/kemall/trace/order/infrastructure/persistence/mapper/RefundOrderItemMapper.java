package com.kemall.trace.order.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trace.order.infrastructure.persistence.entity.RefundOrderItemPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 退款商品明细 Mapper。
 */
@Mapper
public interface RefundOrderItemMapper extends BaseMapper<RefundOrderItemPO> {

    @Select("""
            SELECT * FROM refund_order_item WHERE refund_order_id = #{refundOrderId} ORDER BY id ASC
            """)
    List<RefundOrderItemPO> selectByRefundOrderId(@Param("refundOrderId") long refundOrderId);
}
