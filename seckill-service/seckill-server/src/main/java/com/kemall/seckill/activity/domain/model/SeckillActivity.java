package com.kemall.seckill.activity.domain.model;

import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.error.SeckillErrorCode;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 秒杀活动聚合根（不可变，状态迁移返回新实例）。
 *
 * <p>状态机：DRAFT → PENDING（发布并完成 Redis 预热）→ ACTIVE（到期开始，由查询视图按时间推导）
 * → ENDED；DRAFT/PENDING 可 CANCELED。只有 DRAFT/PENDING 允许修改配置。</p>
 */
@Getter
@Builder(toBuilder = true)
public class SeckillActivity {

    private final Long id;

    private final Long tenantId;

    private final Long shopId;

    private final String activityNo;

    private final String activityName;

    private final String currency;

    private final LocalDateTime startAt;

    private final LocalDateTime endAt;

    private final LocalDateTime preheatAt;

    private final ActivityStatus status;

    private final String description;

    private final int version;

    private final LocalDateTime publishedAt;

    private final LocalDateTime createdAt;

    private final LocalDateTime updatedAt;

    /**
     * 新建草稿。
     */
    public static SeckillActivity draft(Long id, Long tenantId, Long shopId, String activityNo,
                                        String activityName, String currency, LocalDateTime startAt,
                                        LocalDateTime endAt, LocalDateTime preheatAt, String description) {
        return SeckillActivity.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId == null ? 0L : shopId)
                .activityNo(activityNo)
                .activityName(activityName)
                .currency(currency)
                .startAt(startAt)
                .endAt(endAt)
                .preheatAt(preheatAt)
                .status(ActivityStatus.DRAFT)
                .description(description)
                .version(0)
                .build();
    }

    /**
     * 修改配置（仅草稿/待开始）。
     */
    public SeckillActivity updateConfiguration(String activityName, String currency,
                                               LocalDateTime startAt, LocalDateTime endAt,
                                               LocalDateTime preheatAt, String description) {
        assertConfigurationEditable();
        if (!endAt.isAfter(startAt)) {
            throw new SeckillBusinessException(SeckillErrorCode.ACTIVITY_TIME_INVALID,
                    Map.<String, Object>of("startAt", startAt.toString(), "endAt", endAt.toString()));
        }
        if (preheatAt != null && !preheatAt.isBefore(startAt)) {
            throw new SeckillBusinessException(SeckillErrorCode.ACTIVITY_TIME_INVALID,
                    Map.<String, Object>of("preheatAt", preheatAt.toString(), "startAt", startAt.toString()));
        }
        return toBuilder()
                .activityName(activityName)
                .currency(currency)
                .startAt(startAt)
                .endAt(endAt)
                .preheatAt(preheatAt)
                .description(description)
                .version(version + 1)
                .build();
    }

    /**
     * 发布（Redis 预热成功后调用）：进入待开始。
     */
    public SeckillActivity published(LocalDateTime now) {
        assertConfigurationEditable();
        return toBuilder()
                .status(ActivityStatus.PENDING)
                .publishedAt(now)
                .version(version + 1)
                .build();
    }

    /**
     * 取消：草稿/待开始可取消。
     */
    public SeckillActivity canceled() {
        if (status != ActivityStatus.DRAFT && status != ActivityStatus.PENDING) {
            throw new SeckillBusinessException(SeckillErrorCode.ACTIVITY_STATUS_INVALID,
                    Map.<String, Object>of("status", status.name()));
        }
        return toBuilder()
                .status(ActivityStatus.CANCELED)
                .version(version + 1)
                .build();
    }

    /**
     * 只有草稿/待开始允许修改配置与发布。
     */
    public void assertConfigurationEditable() {
        if (status != ActivityStatus.DRAFT && status != ActivityStatus.PENDING) {
            throw new SeckillBusinessException(SeckillErrorCode.ACTIVITY_STATUS_INVALID,
                    Map.<String, Object>of("status", status.name()));
        }
    }

    /**
     * 归属校验：运营只能操作自己租户/店铺的活动。
     */
    public void assertOwnership(long tenantId, long shopId) {
        if (this.tenantId == null || this.tenantId != tenantId
                || (shopId > 0 && this.shopId != null && this.shopId != shopId)) {
            throw new SeckillBusinessException(SeckillErrorCode.ACTIVITY_NOT_FOUND,
                    Map.<String, Object>of("activityId", String.valueOf(id)));
        }
    }
}
