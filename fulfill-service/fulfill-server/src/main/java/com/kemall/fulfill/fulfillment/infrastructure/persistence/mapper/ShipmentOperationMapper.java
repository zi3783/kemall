package com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.ShipmentOperationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 发货操作幂等记录 Mapper。
 */
@Mapper
public interface ShipmentOperationMapper extends BaseMapper<ShipmentOperationPO> {

    /**
     * 按幂等身份查询：uk_tenant_operation_key(tenant_id, operation_type, idempotency_key)。
     */
    @Select("""
            SELECT * FROM shipment_operation
            WHERE tenant_id = #{tenantId} AND operation_type = #{operationType}
              AND idempotency_key = #{idempotencyKey}
            LIMIT 1
            """)
    ShipmentOperationPO selectByKey(@Param("tenantId") long tenantId,
                                    @Param("operationType") int operationType,
                                    @Param("idempotencyKey") String idempotencyKey);
}
