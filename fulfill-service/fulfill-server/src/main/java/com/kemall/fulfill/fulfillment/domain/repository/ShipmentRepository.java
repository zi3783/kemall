package com.kemall.fulfill.fulfillment.domain.repository;

import com.kemall.fulfill.fulfillment.domain.model.Shipment;

import java.util.List;
import java.util.Optional;

/**
 * 发货单/包裹聚合仓储端口。
 */
public interface ShipmentRepository {

    /**
     * 新聚合落库：包裹主记录 + 发货明细（按 fulfillmentOrderItemId 升序）。
     */
    void save(Shipment shipment);

    Optional<Shipment> findById(long tenantId, long shopId, long shipmentId);

    /**
     * 履约单下全部包裹（按 id 升序），用于详情展示。
     */
    List<Shipment> findByFulfillmentOrderId(long tenantId, long shopId, long fulfillmentOrderId);

    /**
     * 是否存在 20 待发货包裹（决定履约单是否停留在 20 处理中）。
     */
    boolean existsPending(long tenantId, long shopId, long fulfillmentOrderId);

    /**
     * 运单号是否已被租户内其它包裹占用（uk_tenant_carrier_tracking 预检）。
     */
    boolean existsByCarrierTracking(long tenantId, String carrierCode, String trackingNo);
}
