package com.kemall.fulfill.logistics.domain.repository;

import com.kemall.fulfill.logistics.domain.model.LogisticsTrack;

import java.util.List;
import java.util.Optional;

/**
 * 物流轨迹仓储端口。
 */
public interface LogisticsTrackRepository {

    /**
     * 落库（uk_tenant_carrier_provider_event 兜底去重）。
     */
    void save(LogisticsTrack track);

    /**
     * 按事件幂等身份查询：uk(tenant_id, carrier_code, provider_event_id)。
     */
    Optional<LogisticsTrack> findByProviderEvent(long tenantId, String carrierCode, String providerEventId);

    /**
     * 包裹轨迹（按发生时间倒序，最新在前）。
     */
    List<LogisticsTrack> findByShipmentId(long tenantId, long shopId, long shipmentId);
}
