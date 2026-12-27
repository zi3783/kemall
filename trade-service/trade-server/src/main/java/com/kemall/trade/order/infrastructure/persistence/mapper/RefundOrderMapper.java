package com.kemall.trade.order.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trade.order.infrastructure.persistence.entity.RefundOrderPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 退款单 Mapper。
 */
@Mapper
public interface RefundOrderMapper extends BaseMapper<RefundOrderPO> {

    @Select("SELECT * FROM refund_order WHERE id = #{refundOrderId} AND deleted = 0 FOR UPDATE")
    RefundOrderPO selectByIdForUpdate(@Param("refundOrderId") long refundOrderId);

    @Select("SELECT * FROM refund_order WHERE id = #{refundOrderId} AND deleted = 0")
    RefundOrderPO selectById(@Param("refundOrderId") long refundOrderId);

    @Select("""
            SELECT * FROM refund_order
            WHERE tenant_id = #{tenantId} AND idempotency_key = #{idempotencyKey} AND deleted = 0
            """)
    RefundOrderPO selectByIdempotencyKey(@Param("tenantId") long tenantId,
                                         @Param("idempotencyKey") String idempotencyKey);
}
