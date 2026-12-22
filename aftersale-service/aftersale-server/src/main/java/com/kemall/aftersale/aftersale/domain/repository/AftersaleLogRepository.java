package com.kemall.aftersale.aftersale.domain.repository;

import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;

import java.util.List;

/**
 * 售后日志仓储端口。
 */
public interface AftersaleLogRepository {

    void save(AftersaleLog log);

    /**
     * 售后单日志（时间升序）。
     */
    List<AftersaleLog> findByAftersale(long tenantId, long shopId, long aftersaleId);
}
