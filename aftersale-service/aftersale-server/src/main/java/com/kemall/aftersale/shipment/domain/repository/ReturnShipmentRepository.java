package com.kemall.aftersale.shipment.domain.repository;

import com.kemall.aftersale.shipment.domain.model.ReturnShipment;

import java.util.Optional;

/**
 * 退货包裹聚合仓储端口。
 */
public interface ReturnShipmentRepository {

    /**
     * 新建包裹（包裹 + 明细一起插入，明细按 aftersale_item_id 升序写入）。
     */
    void save(ReturnShipment shipment);

    /**
     * 更新包裹与明细。
     */
    void update(ReturnShipment shipment);

    /**
     * 按主键查询（含明细）。
     */
    Optional<ReturnShipment> findById(long tenantId, long shopId, long id);

    /**
     * 按主键行锁查询（包裹行 FOR UPDATE + 明细行 FOR UPDATE）。
     */
    Optional<ReturnShipment> findByIdForUpdate(long tenantId, long shopId, long id);

    /**
     * 按包裹单号查询。
     */
    Optional<ReturnShipment> findByReturnNo(long tenantId, String returnNo);

    /**
     * 按承运商 + 运单号定位包裹（物流回调无租户上下文，跨租户定位）。
     */
    Optional<ReturnShipment> findByCarrierTracking(String carrierCode, String trackingNo);

    /**
     * 同租户内是否存在未取消包裹已占用该运单号（填单防重）。
     */
    boolean existsActiveByCarrierTracking(long tenantId, String carrierCode, String trackingNo);

    /**
     * 售后单全部包裹（含明细）。
     */
    java.util.List<ReturnShipment> findByAftersale(long tenantId, long shopId, long aftersaleId);

    /**
     * 跨包裹累计寄回数量（未取消包裹，按明细汇总）：
     * 应用在 aftersale_item 行锁下调用，保证 ≤ approved_qty。
     *
     * @return aftersale_item_id → 累计寄回数量
     */
    java.util.Map<Long, Long> sumReturnedQtyByAftersale(long tenantId, long shopId, long aftersaleId);
}
