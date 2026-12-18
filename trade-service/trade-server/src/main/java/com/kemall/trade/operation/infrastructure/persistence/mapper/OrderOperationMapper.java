package com.kemall.trade.operation.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trade.operation.infrastructure.persistence.entity.OrderOperationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 订单操作 Mapper。
 */
@Mapper
public interface OrderOperationMapper extends BaseMapper<OrderOperationPO> {

    /**
     * 按幂等身份查询（uk_operation_idempotency）。
     */
    @Select("""
            SELECT * FROM order_operation
            WHERE tenant_id = #{tenantId}
              AND operation_type = #{operationType}
              AND idempotency_key = #{idempotencyKey}
            LIMIT 1
            """)
    OrderOperationPO selectByIdempotencyKey(@Param("tenantId") long tenantId,
                                            @Param("operationType") int operationType,
                                            @Param("idempotencyKey") String idempotencyKey);
}
