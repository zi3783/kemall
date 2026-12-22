package com.kemall.aftersale.audit.domain.repository;

import com.kemall.aftersale.audit.domain.model.AftersaleAuditRecord;

import java.util.List;

/**
 * 审核记录仓储端口。
 */
public interface AuditRecordRepository {

    /**
     * 保存审核记录；轮次唯一键冲突抛业务异常（并发审核兜底）。
     */
    void save(AftersaleAuditRecord record);

    /**
     * 查询售后单全部审核记录（轮次升序）。
     */
    List<AftersaleAuditRecord> findByAftersale(long tenantId, long shopId, long aftersaleId);

    /**
     * 查询当前最大审核轮次（无记录返回 0）。
     */
    int maxAuditRound(long tenantId, long shopId, long aftersaleId);
}
