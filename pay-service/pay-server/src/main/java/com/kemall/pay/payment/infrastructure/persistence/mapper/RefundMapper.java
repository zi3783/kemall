package com.kemall.pay.payment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.pay.payment.infrastructure.persistence.entity.RefundPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 退款单 Mapper。
 */
@Mapper
public interface RefundMapper extends BaseMapper<RefundPO> {

    @Select("SELECT * FROM refund WHERE refund_no = #{refundNo}")
    RefundPO selectByRefundNo(@Param("refundNo") String refundNo);

    @Select("SELECT * FROM refund WHERE refund_no = #{refundNo} FOR UPDATE")
    RefundPO selectByRefundNoForUpdate(@Param("refundNo") String refundNo);

    @Select("SELECT * FROM refund WHERE id = #{refundId} FOR UPDATE")
    RefundPO selectByIdForUpdate(@Param("refundId") long refundId);

    @Select("""
            SELECT * FROM refund
            WHERE tenant_id = #{tenantId} AND trade_refund_order_id = #{tradeRefundOrderId}
            """)
    RefundPO selectByTradeRefundOrder(@Param("tenantId") long tenantId,
                                      @Param("tradeRefundOrderId") long tradeRefundOrderId);

    @Select("""
            SELECT * FROM refund
            WHERE tenant_id = #{tenantId} AND trade_refund_order_id = #{tradeRefundOrderId}
            FOR UPDATE
            """)
    RefundPO selectByTradeRefundOrderForUpdate(@Param("tenantId") long tenantId,
                                               @Param("tradeRefundOrderId") long tradeRefundOrderId);

    /**
     * 按状态扫描（未知结果收敛任务用），按更新时间升序避免同一批反复取到同一单。
     */
    @Select("""
            SELECT * FROM refund
            WHERE status = #{status}
            ORDER BY updated_at ASC
            LIMIT #{limit}
            """)
    java.util.List<RefundPO> selectByStatus(@Param("status") int status, @Param("limit") int limit);
}
