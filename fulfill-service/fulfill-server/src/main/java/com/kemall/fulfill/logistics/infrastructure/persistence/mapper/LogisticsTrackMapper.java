package com.kemall.fulfill.logistics.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.fulfill.logistics.infrastructure.persistence.entity.LogisticsTrackPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 物流轨迹 Mapper。
 */
@Mapper
public interface LogisticsTrackMapper extends BaseMapper<LogisticsTrackPO> {

    /**
     * 按事件幂等身份查询：uk_tenant_carrier_provider_event(tenant_id, carrier_code, provider_event_id)。
     */
    @Select("""
            SELECT * FROM logistics_track
            WHERE tenant_id = #{tenantId} AND carrier_code = #{carrierCode}
              AND provider_event_id = #{providerEventId}
            LIMIT 1
            """)
    LogisticsTrackPO selectByProviderEvent(@Param("tenantId") long tenantId,
                                           @Param("carrierCode") String carrierCode,
                                           @Param("providerEventId") String providerEventId);

    /**
     * 包裹轨迹列表：按发生时间倒序（最新在前），发生时间相同时按主键倒序。
     */
    @Select("""
            SELECT * FROM logistics_track
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND shipment_id = #{shipmentId}
            ORDER BY occurred_at DESC, id DESC
            """)
    List<LogisticsTrackPO> selectByShipmentId(@Param("tenantId") long tenantId,
                                              @Param("shopId") long shopId,
                                              @Param("shipmentId") long shipmentId);
}
