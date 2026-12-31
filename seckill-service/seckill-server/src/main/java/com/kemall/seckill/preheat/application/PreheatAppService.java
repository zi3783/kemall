package com.kemall.seckill.preheat.application;

import com.kemall.seckill.activity.domain.model.SeckillActivity;
import com.kemall.seckill.activity.domain.repository.SeckillActivityRepository;
import com.kemall.seckill.config.SeckillProperties;
import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.error.SeckillErrorCode;
import com.kemall.seckill.preheat.application.dto.PreheatResult;
import com.kemall.seckill.preheat.domain.model.SkuBucketPlan;
import com.kemall.seckill.preheat.domain.port.SeckillStorePort;
import com.kemall.seckill.preheat.domain.service.BucketQuotaSplitter;
import com.kemall.seckill.skuquota.domain.repository.SkuQuotaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 发布预热应用服务。
 *
 * <p>顺序：<b>先物化库存（快照 + 各桶库存 + 桶数回写），再改活动状态</b>。
 * 物化幂等，任一步失败都可重复发布；停止售卖则先撤回库存再改状态，避免继续放量。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PreheatAppService {

    private final SeckillActivityRepository activityRepository;

    private final SkuQuotaRepository skuQuotaRepository;

    private final SeckillStorePort seckillStorePort;

    private final SeckillProperties properties;

    public Mono<PreheatResult> publish(long activityId, long tenantId, long shopId) {
        return activityRepository.findById(activityId)
                .switchIfEmpty(Mono.error(new SeckillBusinessException(SeckillErrorCode.ACTIVITY_NOT_FOUND,
                        Map.<String, Object>of("activityId", activityId))))
                .doOnNext(activity -> {
                    activity.assertOwnership(tenantId, shopId);
                    activity.assertConfigurationEditable();
                })
                .flatMap(activity -> skuQuotaRepository.findEnabledByActivityId(activityId).collectList()
                        .flatMap(quotas -> {
                            if (quotas.isEmpty()) {
                                return Mono.error(new SeckillBusinessException(SeckillErrorCode.SKU_QUOTA_NOT_READY,
                                        Map.<String, Object>of("activityId", activityId)));
                            }
                            List<SkuBucketPlan> plans = quotas.stream()
                                    .map(quota -> BucketQuotaSplitter.split(quota,
                                            properties.getBucket().getMaxPerBucket(),
                                            properties.getBucket().getMaxCount()))
                                    .toList();
                            return seckillStorePort.materialize(activity, plans)
                                    .then(updateBucketCounts(plans))
                                    .onErrorResume(e -> !(e instanceof SeckillBusinessException), e -> {
                                        log.error("[SECKILL][PREHEAT] 物化库存失败 activityId={}", activityId, e);
                                        return Mono.error(new SeckillBusinessException(
                                                SeckillErrorCode.PREHEAT_FAILED,
                                                Map.<String, Object>of("activityId", activityId), e));
                                    })
                                    .then(markPublished(activity))
                                    .map(published -> new PreheatResult(activityId, plans.size(),
                                            plans.stream().mapToInt(SkuBucketPlan::bucketCount).sum(),
                                            plans.stream().mapToLong(SkuBucketPlan::totalStock).sum(),
                                            published.getPublishedAt()));
                        }));
    }

    public Mono<SeckillActivity> cancel(long activityId, long tenantId, long shopId) {
        return activityRepository.findById(activityId)
                .switchIfEmpty(Mono.error(new SeckillBusinessException(SeckillErrorCode.ACTIVITY_NOT_FOUND,
                        Map.<String, Object>of("activityId", activityId))))
                .doOnNext(activity -> activity.assertOwnership(tenantId, shopId))
                .flatMap(activity -> {
                    SeckillActivity next = activity.canceled();
                    return skuQuotaRepository.findByActivityId(activityId).collectList()
                            .flatMap(quotas -> seckillStorePort.withdraw(activity, quotas))
                            .then(activityRepository.update(next, activity.getVersion()))
                            .flatMap(updated -> updated ? Mono.just(next)
                                    : Mono.error(new SeckillBusinessException(SeckillErrorCode.ACTIVITY_STATUS_INVALID,
                                    Map.<String, Object>of("activityId", activityId, "reason", "版本冲突，请刷新后重试"))));
                })
                .doOnNext(canceled -> log.info("[SECKILL][PREHEAT] 活动已取消 activityId={}", activityId));
    }

    private Mono<Void> updateBucketCounts(List<SkuBucketPlan> plans) {
        return Flux.fromIterable(plans)
                .concatMap(plan -> skuQuotaRepository.updateBucketCount(plan.quota().getId(), plan.bucketCount()))
                .then();
    }

    private Mono<SeckillActivity> markPublished(SeckillActivity activity) {
        SeckillActivity next = activity.published(LocalDateTime.now());
        return activityRepository.update(next, activity.getVersion())
                .flatMap(updated -> updated ? Mono.just(next)
                        : Mono.error(new SeckillBusinessException(SeckillErrorCode.ACTIVITY_STATUS_INVALID,
                        Map.<String, Object>of("activityId", activity.getId(), "reason", "版本冲突，请刷新后重试"))));
    }
}
