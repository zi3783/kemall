package com.kemall.aftersale.audit.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.audit.domain.model.AftersaleAuditRecord;
import com.kemall.aftersale.audit.domain.model.AuditResult;
import com.kemall.aftersale.audit.domain.repository.AuditRecordRepository;
import com.kemall.aftersale.audit.infrastructure.persistence.entity.AftersaleAuditRecordPO;
import com.kemall.aftersale.audit.infrastructure.persistence.mapper.AftersaleAuditRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 审核记录仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class AuditRecordRepositoryImpl implements AuditRecordRepository {

    private final AftersaleAuditRecordMapper auditRecordMapper;

    @Override
    public void save(AftersaleAuditRecord record) {
        AftersaleAuditRecordPO po = new AftersaleAuditRecordPO();
        po.setId(record.getId() == null ? IdWorker.getId() : record.getId());
        po.setTenantId(record.getTenantId());
        po.setShopId(record.getShopId());
        po.setAftersaleId(record.getAftersaleId());
        po.setAuditRound(record.getAuditRound());
        po.setAuditResult(record.getAuditResult() == null ? null : record.getAuditResult().code());
        po.setApprovedAmount(record.getApprovedAmount());
        po.setAuditorType(record.getAuditorType());
        po.setAuditorId(record.getAuditorId());
        po.setAuditRemark(record.getAuditRemark());
        try {
            auditRecordMapper.insert(po);
        } catch (DuplicateKeyException e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AUDIT_ROUND_CONFLICT,
                    java.util.Map.of("auditRound", String.valueOf(record.getAuditRound())));
        }
        record.setId(po.getId());
    }

    @Override
    public List<AftersaleAuditRecord> findByAftersale(long tenantId, long shopId, long aftersaleId) {
        return auditRecordMapper.selectList(new LambdaQueryWrapper<AftersaleAuditRecordPO>()
                        .eq(AftersaleAuditRecordPO::getTenantId, tenantId)
                        .eq(AftersaleAuditRecordPO::getShopId, shopId)
                        .eq(AftersaleAuditRecordPO::getAftersaleId, aftersaleId)
                        .orderByAsc(AftersaleAuditRecordPO::getAuditRound))
                .stream().map(this::toDomain).toList();
    }

    @Override
    public int maxAuditRound(long tenantId, long shopId, long aftersaleId) {
        return auditRecordMapper.maxAuditRound(tenantId, shopId, aftersaleId);
    }

    private AftersaleAuditRecord toDomain(AftersaleAuditRecordPO po) {
        return AftersaleAuditRecord.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .auditRound(po.getAuditRound())
                .auditResult(AuditResult.fromCode(po.getAuditResult()))
                .approvedAmount(po.getApprovedAmount())
                .auditorType(po.getAuditorType())
                .auditorId(po.getAuditorId())
                .auditRemark(po.getAuditRemark())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
