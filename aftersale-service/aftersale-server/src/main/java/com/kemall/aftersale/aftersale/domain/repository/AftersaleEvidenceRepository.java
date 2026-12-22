package com.kemall.aftersale.aftersale.domain.repository;

import com.kemall.aftersale.aftersale.domain.model.AftersaleEvidence;

import java.util.List;

/**
 * 售后凭证仓储端口。
 */
public interface AftersaleEvidenceRepository {

    /**
     * 批量保存凭证（按 id 升序写入）。
     */
    void saveAll(List<AftersaleEvidence> evidences);

    /**
     * 查询售后单全部凭证（按 sortOrder、id 升序）。
     */
    List<AftersaleEvidence> findByAftersale(long tenantId, long shopId, long aftersaleId);
}
