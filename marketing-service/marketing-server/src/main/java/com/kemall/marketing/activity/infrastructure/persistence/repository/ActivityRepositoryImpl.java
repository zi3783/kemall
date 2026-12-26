package com.kemall.marketing.activity.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.activity.domain.model.Activity;
import com.kemall.marketing.activity.domain.model.ActivityStatus;
import com.kemall.marketing.activity.domain.model.ActivityType;
import com.kemall.marketing.activity.domain.repository.ActivityQuery;
import com.kemall.marketing.activity.domain.repository.ActivityRepository;
import com.kemall.marketing.activity.infrastructure.persistence.entity.ActivityPO;
import com.kemall.marketing.activity.infrastructure.persistence.mapper.ActivityMapper;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 活动仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class ActivityRepositoryImpl implements ActivityRepository {

    private final ActivityMapper activityMapper;

    @Override
    public void save(Activity activity) {
        ActivityPO po = toPO(activity);
        po.setId(activity.getId() == null ? IdWorker.getId() : activity.getId());
        activityMapper.insert(po);
        activity.setId(po.getId());
        activity.setCreatedAt(po.getCreatedAt());
        activity.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public void update(Activity activity) {
        ActivityPO po = toPO(activity);
        int affected = activityMapper.updateById(po);
        if (affected == 0) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_STATUS_INVALID,
                    Map.of("activityId", String.valueOf(activity.getId())));
        }
        activity.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public Optional<Activity> findByActivityNo(long tenantId, long shopId, String activityNo) {
        return Optional.ofNullable(toDomain(activityMapper.findByActivityNo(tenantId, shopId, activityNo)));
    }

    @Override
    public List<Activity> findActiveCandidates(long tenantId, java.util.Collection<Long> shopIds,
                                               java.time.LocalDateTime at) {
        if (shopIds == null || shopIds.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<ActivityPO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ActivityPO::getTenantId, tenantId)
                .in(ActivityPO::getShopId, shopIds)
                .eq(ActivityPO::getStatus, ActivityStatus.ACTIVE.code())
                .gt(ActivityPO::getRuleVersion, 0)
                .le(ActivityPO::getStartAt, at)
                .gt(ActivityPO::getEndAt, at)
                .orderByDesc(ActivityPO::getShopId)
                .orderByAsc(ActivityPO::getId);
        return activityMapper.selectList(wrapper).stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<Activity> findByActivityNoForUpdate(long tenantId, long shopId, String activityNo) {
        return Optional.ofNullable(toDomain(activityMapper.findByActivityNoForUpdate(tenantId, shopId, activityNo)));
    }

    @Override
    public void publish(long tenantId, long shopId, long id, int ruleVersion, ActivityStatus status) {
        int affected = activityMapper.publish(tenantId, shopId, id, ruleVersion, status.code());
        if (affected == 0) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_STATUS_INVALID,
                    Map.of("activityId", String.valueOf(id)));
        }
    }

    @Override
    public void updateStatus(long tenantId, long shopId, long id,
                             ActivityStatus targetStatus, ActivityStatus... expectedStatuses) {
        String expected = Arrays.stream(expectedStatuses)
                .map(ActivityStatus::code)
                .map(String::valueOf)
                .collect(Collectors.joining(","));
        int affected = activityMapper.updateStatus(tenantId, shopId, id, targetStatus.code(), expected);
        if (affected == 0) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_STATUS_INVALID,
                    Map.of("activityId", String.valueOf(id),
                            "targetStatus", targetStatus.name()));
        }
    }

    @Override
    public List<Activity> page(ActivityQuery query, int offset, int limit) {
        return activityMapper.selectList(wrapperOf(query)
                        .orderByDesc(ActivityPO::getCreatedAt)
                        .orderByDesc(ActivityPO::getId)
                        .last("LIMIT " + Math.max(offset, 0) + ", " + Math.max(limit, 1)))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long count(ActivityQuery query) {
        Long total = activityMapper.selectCount(wrapperOf(query));
        return total == null ? 0L : total;
    }

    private LambdaQueryWrapper<ActivityPO> wrapperOf(ActivityQuery query) {
        LambdaQueryWrapper<ActivityPO> wrapper = new LambdaQueryWrapper<>();
        if (query == null) {
            return wrapper;
        }
        if (query.tenantId() != null) {
            wrapper.eq(ActivityPO::getTenantId, query.tenantId());
        }
        if (query.shopId() != null) {
            wrapper.eq(ActivityPO::getShopId, query.shopId());
        }
        if (query.activityType() != null) {
            wrapper.eq(ActivityPO::getActivityType, query.activityType().code());
        }
        if (query.status() != null) {
            wrapper.eq(ActivityPO::getStatus, query.status().code());
        }
        if (query.activityName() != null && !query.activityName().isBlank()) {
            wrapper.like(ActivityPO::getActivityName, query.activityName());
        }
        return wrapper;
    }

    private ActivityPO toPO(Activity activity) {
        ActivityPO po = new ActivityPO();
        po.setId(activity.getId());
        po.setTenantId(activity.getTenantId());
        po.setShopId(activity.getShopId());
        po.setActivityNo(activity.getActivityNo());
        po.setActivityName(activity.getActivityName());
        po.setActivityType(activity.getActivityType() == null ? null : activity.getActivityType().code());
        po.setRuleVersion(activity.getRuleVersion());
        po.setStartAt(activity.getStartAt());
        po.setEndAt(activity.getEndAt());
        po.setStackable(activity.isStackable() ? 1 : 0);
        po.setStatus(activity.getStatus() == null ? null : activity.getStatus().code());
        po.setDescription(activity.getDescription());
        po.setCreatedAt(activity.getCreatedAt());
        po.setUpdatedAt(activity.getUpdatedAt());
        return po;
    }

    private Activity toDomain(ActivityPO po) {
        if (po == null) {
            return null;
        }
        return Activity.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .activityNo(po.getActivityNo())
                .activityName(po.getActivityName())
                .activityType(ActivityType.fromCode(po.getActivityType()))
                .ruleVersion(po.getRuleVersion() == null ? 0 : po.getRuleVersion())
                .startAt(po.getStartAt())
                .endAt(po.getEndAt())
                .stackable(po.getStackable() != null && po.getStackable() == 1)
                .status(ActivityStatus.fromCode(po.getStatus()))
                .description(po.getDescription())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
