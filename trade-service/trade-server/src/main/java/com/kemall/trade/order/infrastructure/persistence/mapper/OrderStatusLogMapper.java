package com.kemall.trade.order.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trade.order.infrastructure.persistence.entity.OrderStatusLogPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 订单状态日志 Mapper（append-only）。
 */
@Mapper
public interface OrderStatusLogMapper extends BaseMapper<OrderStatusLogPO> {
}
