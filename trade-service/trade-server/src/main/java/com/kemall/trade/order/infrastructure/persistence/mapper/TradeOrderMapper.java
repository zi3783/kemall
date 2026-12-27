package com.kemall.trade.order.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trade.order.infrastructure.persistence.entity.TradeOrderPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 店铺子订单 Mapper。
 */
@Mapper
public interface TradeOrderMapper extends BaseMapper<TradeOrderPO> {

    @Select("""
            SELECT * FROM trade_order
            WHERE tenant_id = #{tenantId} AND order_no = #{orderNo}
            LIMIT 1
            """)
    TradeOrderPO selectByOrderNo(@Param("tenantId") long tenantId, @Param("orderNo") String orderNo);

    /**
     * 按秒杀请求号查询（秒杀消息重投幂等判据，依赖 uk_seckill_request）。
     */
    @Select("""
            SELECT * FROM trade_order
            WHERE tenant_id = #{tenantId} AND seckill_request_no = #{requestNo}
            LIMIT 1
            """)
    TradeOrderPO selectBySeckillRequestNo(@Param("tenantId") long tenantId, @Param("requestNo") String requestNo);

    @Select("""
            SELECT * FROM trade_order
            WHERE tenant_id = #{tenantId} AND order_no = #{orderNo}
            LIMIT 1
            FOR UPDATE
            """)
    TradeOrderPO selectByOrderNoForUpdate(@Param("tenantId") long tenantId, @Param("orderNo") String orderNo);

    /**
     * 订单组全部子订单，按 id 升序（组取消稳定顺序加锁的基础）。
     */
    @Select("""
            SELECT * FROM trade_order
            WHERE tenant_id = #{tenantId} AND order_group_id = #{orderGroupId}
            ORDER BY id ASC
            """)
    List<TradeOrderPO> selectByGroupId(@Param("tenantId") long tenantId, @Param("orderGroupId") long orderGroupId);
}
