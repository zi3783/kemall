package com.kemall.fulfill.fulfillment.domain.repository;

import com.kemall.fulfill.fulfillment.domain.model.Shipment;

import java.util.List;
import java.util.Map;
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
     * 20 待发货包裹已占用的数量：fulfillmentOrderItemId → 数量（未确认发货，不计入 shipped）。
     */
    Map<Long, Long> reservedQuantities(long tenantId, long shopId, long fulfillmentOrderId);

    /**
     * 运单号是否已被租户内其它包裹占用（uk_tenant_carrier_tracking 预检）。
     */
    boolean existsByCarrierTracking(long tenantId, String carrierCode, String trackingNo);

    /**
     * 店铺端按发货单号查询（tenant + shop 双隔离）。
     */
    Optional<Shipment> findByShipmentNo(long tenantId, long shopId, String shipmentNo);

    /**
     * 店铺端按发货单号加行锁查询（确认发货/签收/轨迹写入）。
     */
    Optional<Shipment> findByShipmentNoForUpdate(long tenantId, long shopId, String shipmentNo);

    /**
     * 按主键加行锁（物流回调已解析出 tenant/shop 后使用）。
     */
    Optional<Shipment> findByIdForUpdate(long tenantId, long shopId, long shipmentId);

    /**
     * 按承运商 + 运单号定位包裹（物流回调无租户上下文时使用）。
     */
    Optional<Shipment> findByCarrierTracking(String carrierCode, String trackingNo);

    /**
     * 更新包裹状态与业务字段（乐观锁 version，冲突返回 47025）。
     */
    void update(Shipment shipment);
}
