package com.kemall.aftersale.inspection.domain.repository;

import com.kemall.aftersale.inspection.domain.model.AftersaleInspection;
import com.kemall.aftersale.inspection.domain.model.AftersaleInspectionItem;

import java.util.List;
import java.util.Optional;

/**
 * 验收记录仓储端口。
 */
public interface InspectionRepository {

    /**
     * 新建验收记录（记录 + 明细一起插入，明细按 aftersale_item_id 升序）。
     */
    void save(AftersaleInspection inspection);

    /**
     * 更新验收记录与明细（明细按 aftersale_item_id 升序更新）。
     */
    void update(AftersaleInspection inspection);

    /**
     * 按主键查询（含明细）。
     */
    Optional<AftersaleInspection> findById(long tenantId, long shopId, long id);

    /**
     * 按主键行锁查询（验收记录行 FOR UPDATE + 明细行 FOR UPDATE）。
     */
    Optional<AftersaleInspection> findByIdForUpdate(long tenantId, long shopId, long id);

    /**
     * 包裹全部验收记录（轮次升序）。
     */
    List<AftersaleInspection> findByShipment(long tenantId, long shopId, long returnShipmentId);

    /**
     * 当前最大验收轮次（无记录返回 0）。
     */
    int maxInspectionRound(long tenantId, long shopId, long returnShipmentId);

    /**
     * 售后单全部验收明细（跨包裹跨轮次，按 aftersale_item_id 升序）。
     *
     * <p>用于：明细累计已验收数量校验、整单验收结论（存在通过 → 处理中）判定。</p>
     */
    java.util.List<AftersaleInspectionItem> findItemsByAftersale(long tenantId, long shopId, long aftersaleId);
}
