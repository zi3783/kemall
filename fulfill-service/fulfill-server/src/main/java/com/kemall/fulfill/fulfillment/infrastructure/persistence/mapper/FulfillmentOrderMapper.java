package com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.FulfillmentOrderPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 履约单 Mapper。
 */
@Mapper
public interface FulfillmentOrderMapper extends BaseMapper<FulfillmentOrderPO> {

    @Select("""
            SELECT * FROM fulfillment_order
            WHERE tenant_id = #{tenantId} AND order_id = #{orderId}
            LIMIT 1
            """)
    FulfillmentOrderPO selectByOrderId(@Param("tenantId") long tenantId, @Param("orderId") long orderId);

    @Select("""
            SELECT * FROM fulfillment_order
            WHERE tenant_id = #{tenantId} AND order_no = #{orderNo}
            LIMIT 1
            """)
    FulfillmentOrderPO selectByOrderNo(@Param("tenantId") long tenantId, @Param("orderNo") String orderNo);

    @Select("""
            SELECT * FROM fulfillment_order
            WHERE tenant_id = #{tenantId} AND fulfillment_no = #{fulfillmentNo}
            LIMIT 1
            """)
    FulfillmentOrderPO selectByTenantFulfillmentNo(@Param("tenantId") long tenantId,
                                                  @Param("fulfillmentNo") String fulfillmentNo);

    @Select("""
            SELECT * FROM fulfillment_order
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND fulfillment_no = #{fulfillmentNo}
            LIMIT 1
            """)
    FulfillmentOrderPO selectByFulfillmentNo(@Param("tenantId") long tenantId,
                                            @Param("shopId") long shopId,
                                            @Param("fulfillmentNo") String fulfillmentNo);

    @Select("""
            SELECT * FROM fulfillment_order
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND fulfillment_no = #{fulfillmentNo}
            LIMIT 1
            FOR UPDATE
            """)
    FulfillmentOrderPO selectByFulfillmentNoForUpdate(@Param("tenantId") long tenantId,
                                                      @Param("shopId") long shopId,
                                                      @Param("fulfillmentNo") String fulfillmentNo);
}
