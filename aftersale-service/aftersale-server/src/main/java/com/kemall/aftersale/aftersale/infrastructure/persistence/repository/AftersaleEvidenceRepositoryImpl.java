package com.kemall.aftersale.aftersale.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.aftersale.aftersale.domain.model.AftersaleEvidence;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleEvidenceRepository;
import com.kemall.aftersale.aftersale.infrastructure.persistence.entity.AftersaleEvidencePO;
import com.kemall.aftersale.aftersale.infrastructure.persistence.mapper.AftersaleEvidenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * 售后凭证仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class AftersaleEvidenceRepositoryImpl implements AftersaleEvidenceRepository {

    private final AftersaleEvidenceMapper evidenceMapper;

    @Override
    public void saveAll(List<AftersaleEvidence> evidences) {
        if (evidences == null || evidences.isEmpty()) {
            return;
        }
        evidences.stream()
                .sorted(Comparator.comparing(AftersaleEvidence::getId))
                .map(this::toPO)
                .forEach(evidenceMapper::insert);
    }

    @Override
    public List<AftersaleEvidence> findByAftersale(long tenantId, long shopId, long aftersaleId) {
        return evidenceMapper.selectList(new LambdaQueryWrapper<AftersaleEvidencePO>()
                        .eq(AftersaleEvidencePO::getTenantId, tenantId)
                        .eq(AftersaleEvidencePO::getShopId, shopId)
                        .eq(AftersaleEvidencePO::getAftersaleId, aftersaleId)
                        .orderByAsc(AftersaleEvidencePO::getSortOrder)
                        .orderByAsc(AftersaleEvidencePO::getId))
                .stream().map(this::toDomain).toList();
    }

    private AftersaleEvidencePO toPO(AftersaleEvidence evidence) {
        AftersaleEvidencePO po = new AftersaleEvidencePO();
        po.setId(evidence.getId() == null ? IdWorker.getId() : evidence.getId());
        po.setTenantId(evidence.getTenantId());
        po.setShopId(evidence.getShopId());
        po.setAftersaleId(evidence.getAftersaleId());
        po.setAftersaleItemId(evidence.getAftersaleItemId());
        po.setMediaType(evidence.getMediaType());
        po.setFileUrl(evidence.getFileUrl());
        po.setFileName(evidence.getFileName());
        po.setFileSize(evidence.getFileSize());
        po.setSortOrder(evidence.getSortOrder());
        po.setCreatedAt(LocalDateTime.now());
        return po;
    }

    private AftersaleEvidence toDomain(AftersaleEvidencePO po) {
        return AftersaleEvidence.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .aftersaleItemId(po.getAftersaleItemId())
                .mediaType(po.getMediaType())
                .fileUrl(po.getFileUrl())
                .fileName(po.getFileName())
                .fileSize(po.getFileSize())
                .sortOrder(po.getSortOrder())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
