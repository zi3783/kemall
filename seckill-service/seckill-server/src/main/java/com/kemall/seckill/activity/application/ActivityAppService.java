package com.kemall.seckill.activity.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.seckill.activity.application.dto.ActivityUpsertCommand;
import com.kemall.seckill.activity.domain.model.SeckillActivity;
import com.kemall.seckill.activity.domain.repository.SeckillActivityRepository;
import com.kemall.seckill.error.SeckillErrorCode;
import com.kemall.seckill.error.SeckillBusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * 秒杀活动配置应用服务（纯配置维护，不触碰 Redis）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityAppService {

    /** 活动编号前缀 */
    private static final String ACTIVITY_NO_PREFIX = "SK";

    private final SeckillActivityRepository activityRepository;

    public Mono<SeckillActivity> create(long tenantId, long shopId, ActivityUpsertCommand command) {
        command.validate();
        long id = IdWorker.getId();
        SeckillActivity activity = SeckillActivity.draft(id, tenantId, shopId,
                ACTIVITY_NO_PREFIX + id, command.activityName(), command.currency(),
                command.startAt(), command.endAt(), command.preheatAt(), command.description());
        return activityRepository.insert(activity)
                .doOnNext(created -> log.info("[SECKILL][ACTIVITY] 创建活动 activityId={} activityNo={} tenantId={}",
                        created.getId(), created.getActivityNo(), tenantId));
    }

    public Mono<PageResult<SeckillActivity>> list(long tenantId, long shopId, Integer status, PageQuery pageQuery) {
        return activityRepository.findPage(tenantId, shopId, status, pageQuery.offset(), pageQuery.size()).collectList()
                .flatMap(records -> activityRepository.count(tenantId, shopId, status)
                        .map(total -> PageResult.of(records, total, pageQuery.page(), pageQuery.size())));
    }

    public Mono<SeckillActivity> detail(long activityId, long tenantId, long shopId) {
        return activityRepository.findById(activityId)
                .switchIfEmpty(Mono.error(new SeckillBusinessException(SeckillErrorCode.ACTIVITY_NOT_FOUND,
                        Map.<String, Object>of("activityId", activityId))))
                .doOnNext(activity -> activity.assertOwnership(tenantId, shopId));
    }

    public Mono<SeckillActivity> update(long activityId, long tenantId, long shopId,
                                        ActivityUpsertCommand command) {
        command.validate();
        return detail(activityId, tenantId, shopId)
                .flatMap(current -> persistUpdate(current.updateConfiguration(
                        command.activityName(), command.currency(), command.startAt(),
                        command.endAt(), command.preheatAt(), command.description()), current.getVersion()));
    }

    /**
     * 乐观锁落库：版本冲突转 409。
     */
    Mono<SeckillActivity> persistUpdate(SeckillActivity next, int expectedVersion) {
        return activityRepository.update(next, expectedVersion)
                .flatMap(updated -> updated ? Mono.just(next)
                        : Mono.error(new SeckillBusinessException(SeckillErrorCode.ACTIVITY_STATUS_INVALID,
                        Map.<String, Object>of("activityId", next.getId(), "reason", "版本冲突，请刷新后重试"))));
    }
}
