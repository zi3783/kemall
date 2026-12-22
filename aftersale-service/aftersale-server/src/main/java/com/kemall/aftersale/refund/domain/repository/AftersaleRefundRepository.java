package com.kemall.aftersale.refund.domain.repository;

import com.kemall.aftersale.refund.domain.model.AftersaleRefundRecord;

import java.util.List;
import java.util.Optional;

/**
 * 售后退款关联仓储端口。
 */
public interface AftersaleRefundRepository {

    /**
     * 新建退款关联（记录 + 明细一起插入，明细按 aftersale_item_id 升序）。
     */
    void save(AftersaleRefundRecord record);

    /**
     * 更新退款关联（状态推进）。
     */
    void update(AftersaleRefundRecord record);

    /**
     * 按主键查询（含明细）。
     */
    Optional<AftersaleRefundRecord> findById(long tenantId, long shopId, long id);

    /**
     * 按退款单号查询（事件消费定位）。
     */
    Optional<AftersaleRefundRecord> findByRefundNo(long tenantId, String refundNo);

    /**
     * 售后单全部退款关联（创建时间升序）。
     */
    List<AftersaleRefundRecord> findByAftersale(long tenantId, long shopId, long aftersaleId);
}
