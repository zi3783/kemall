package com.kemall.marketing.activity.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.activity.domain.model.ActivityVersion;
import com.kemall.marketing.activity.domain.model.ActivityVersionStatus;
import com.kemall.marketing.activity.domain.repository.ActivityVersionRepository;
import com.kemall.marketing.activity.infrastructure.persistence.entity.ActivityVersionPO;
import com.kemall.marketing.activity.infrastructure.persistence.mapper.ActivityVersionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 活动版本仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class ActivityVersionRepositoryImpl implements ActivityVersionRepository {

    private final ActivityVersionMapper versionMapper;

    @Override
    public void save(ActivityVersion version) {
        ActivityVersionPO po = toPO(version);
        po.setId(version.getId() == null ? IdWorker.getId() : version.getId());
        versionMapper.insert(po);
        version.setId(po.getId());
        version.setCreatedAt(po.getCreatedAt());
        version.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public Optional<ActivityVersion> findByActivityAndVersion(long tenantId, long activityId, int ruleVersion) {
        return Optional.ofNullable(toDomain(versionMapper.findByActivityAndVersion(tenantId, activityId, ruleVersion)));
    }

    @Override
    public Optional<ActivityVersion> findByActivityAndVersionForUpdate(long tenantId, long activityId, int ruleVersion) {
        return Optional.ofNullable(toDomain(
                versionMapper.findByActivityAndVersionForUpdate(tenantId, activityId, ruleVersion)));
    }

    @Override
    public Optional<ActivityVersion> findDraftVersion(long tenantId, long activityId) {
        return Optional.ofNullable(toDomain(versionMapper.findDraftVersion(tenantId, activityId)));
    }

    @Override
    public Optional<ActivityVersion> findPublishedVersion(long tenantId, long activityId) {
        return Optional.ofNullable(toDomain(versionMapper.findPublishedVersion(tenantId, activityId)));
    }

    @Override
    public int maxRuleVersion(long tenantId, long activityId) {
        return versionMapper.maxRuleVersion(tenantId, activityId);
    }

    @Override
    public void publish(long tenantId, long id, LocalDateTime publishedAt, Long publishedBy) {
        int affected = versionMapper.publish(tenantId, id, publishedAt, publishedBy);
        if (affected == 0) {
            throw new com.kemall.marketing.common.exception.MarketingBusinessException(
                    com.kemall.marketing.common.exception.MarketingErrorCode.ACTIVITY_VERSION_STATUS_INVALID);
        }
    }

    @Override
    public void retirePublished(long tenantId, long activityId, LocalDateTime retiredAt) {
        versionMapper.retirePublished(tenantId, activityId, retiredAt);
    }

    private ActivityVersionPO toPO(ActivityVersion version) {
        ActivityVersionPO po = new ActivityVersionPO();
        po.setId(version.getId());
        po.setTenantId(version.getTenantId());
        po.setShopId(version.getShopId());
        po.setActivityId(version.getActivityId());
        po.setRuleVersion(version.getRuleVersion());
        po.setStatus(version.getStatus() == null ? null : version.getStatus().code());
        po.setVersionSnapshot(version.getVersionSnapshot());
        po.setPublishedAt(version.getPublishedAt());
        po.setPublishedBy(version.getPublishedBy());
        po.setRetiredAt(version.getRetiredAt());
        po.setCreatedAt(version.getCreatedAt());
        po.setUpdatedAt(version.getUpdatedAt());
        return po;
    }

    private ActivityVersion toDomain(ActivityVersionPO po) {
        if (po == null) {
            return null;
        }
        return ActivityVersion.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .activityId(nz(po.getActivityId()))
                .ruleVersion(po.getRuleVersion() == null ? 0 : po.getRuleVersion())
                .status(ActivityVersionStatus.fromCode(po.getStatus()))
                .versionSnapshot(po.getVersionSnapshot())
                .publishedAt(po.getPublishedAt())
                .publishedBy(po.getPublishedBy())
                .retiredAt(po.getRetiredAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
