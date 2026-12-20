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
}
