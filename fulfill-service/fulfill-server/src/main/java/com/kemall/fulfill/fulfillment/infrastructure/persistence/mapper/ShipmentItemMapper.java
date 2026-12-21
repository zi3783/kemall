package com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.ShipmentItemPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 发货商品明细 Mapper。
 */
@Mapper
public interface ShipmentItemMapper extends BaseMapper<ShipmentItemPO> {

    /**
     * 批量按包裹查询（避免 N+1），按 id 升序。
     */
    @Select("""
            <script>
            SELECT * FROM shipment_item
            WHERE tenant_id = #{tenantId}
              AND shipment_id IN
              <foreach collection="shipmentIds" item="shipmentId" open="(" separator="," close=")">
                  #{shipmentId}
              </foreach>
            ORDER BY id ASC
            </script>
            """)
    List<ShipmentItemPO> selectByShipmentIds(@Param("tenantId") long tenantId,
                                             @Param("shipmentIds") Collection<Long> shipmentIds);

    /**
     * 履约单下 20 待发货包裹占用的发货明细（用于计算 reserved / available），按明细主键升序。
     */
    @Select("""
            SELECT si.* FROM shipment_item si
            INNER JOIN shipment s
                    ON s.tenant_id = si.tenant_id AND s.shop_id = si.shop_id AND s.id = si.shipment_id
            WHERE si.tenant_id = #{tenantId} AND si.shop_id = #{shopId}
              AND si.fulfillment_order_id = #{fulfillmentOrderId}
              AND s.status = 20
            ORDER BY si.fulfillment_order_item_id ASC
            """)
    List<ShipmentItemPO> selectPendingByFulfillmentOrderId(@Param("tenantId") long tenantId,
                                                           @Param("shopId") long shopId,
                                                           @Param("fulfillmentOrderId") long fulfillmentOrderId);
}
