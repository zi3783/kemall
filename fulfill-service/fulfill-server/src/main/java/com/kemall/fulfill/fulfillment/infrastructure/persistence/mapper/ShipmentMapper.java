package com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.ShipmentPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 发货单/包裹 Mapper。
 */
@Mapper
public interface ShipmentMapper extends BaseMapper<ShipmentPO> {

    @Select("""
            SELECT * FROM shipment
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{shipmentId}
            LIMIT 1
            """)
    ShipmentPO selectByIdAndShop(@Param("tenantId") long tenantId,
                                 @Param("shopId") long shopId,
                                 @Param("shipmentId") long shipmentId);

    /**
     * 履约单下全部包裹，按 id 升序（稳定顺序）。
     */
    @Select("""
            SELECT * FROM shipment
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId}
              AND fulfillment_order_id = #{fulfillmentOrderId}
            ORDER BY id ASC
            """)
    List<ShipmentPO> selectByFulfillmentOrderId(@Param("tenantId") long tenantId,
                                                @Param("shopId") long shopId,
                                                @Param("fulfillmentOrderId") long fulfillmentOrderId);

    /**
     * 20 待发货包裹数量（决定履约单是否停留在 20 处理中）。
     */
    @Select("""
            SELECT COUNT(*) FROM shipment
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId}
              AND fulfillment_order_id = #{fulfillmentOrderId}
              AND status = 20
            """)
    long countPending(@Param("tenantId") long tenantId,
                      @Param("shopId") long shopId,
                      @Param("fulfillmentOrderId") long fulfillmentOrderId);

    /**
     * 运单号占用检查（uk_tenant_carrier_tracking）。
     */
    @Select("""
            SELECT COUNT(*) FROM shipment
            WHERE tenant_id = #{tenantId} AND carrier_code = #{carrierCode} AND tracking_no = #{trackingNo}
            """)
    long countByCarrierTracking(@Param("tenantId") long tenantId,
                                @Param("carrierCode") String carrierCode,
                                @Param("trackingNo") String trackingNo);
}
