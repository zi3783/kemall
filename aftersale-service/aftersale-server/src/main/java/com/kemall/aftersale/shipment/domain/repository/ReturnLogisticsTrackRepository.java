package com.kemall.aftersale.shipment.domain.repository;

import com.kemall.aftersale.shipment.domain.model.ReturnLogisticsTrack;

import java.util.List;

/**
 * 退货物流轨迹仓储端口。
 */
public interface ReturnLogisticsTrackRepository {

    /**
     * 保存轨迹（双幂等唯一键兜底重复回调）。
     */
    void save(ReturnLogisticsTrack track);

    /**
     * 包裹轨迹列表（发生时间升序）。
     */
    List<ReturnLogisticsTrack> findByShipment(long tenantId, long shopId, long returnShipmentId);
}
