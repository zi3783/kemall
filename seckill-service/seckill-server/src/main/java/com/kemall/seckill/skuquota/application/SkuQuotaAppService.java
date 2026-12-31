package com.kemall.seckill.skuquota.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.seckill.activity.domain.model.SeckillActivity;
import com.kemall.seckill.activity.domain.repository.SeckillActivityRepository;
import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.error.SeckillErrorCode;
import com.kemall.seckill.skuquota.application.dto.SkuQuotaUpsertCommand;
import com.kemall.seckill.skuquota.domain.model.SkuQuota;
import com.kemall.seckill.skuquota.domain.model.SkuQuotaStatus;
import com.kemall.seckill.skuquota.domain.repository.SkuQuotaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 秒杀商品配额应用服务。
 *
 * <p>配额配置只在活动草稿/待开始阶段可改：一旦发布，Redis 库存桶已按 {@code quotaTotal} 切分，
 * 再改数据库不会影响已预热的桶，必须重新发布。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkuQuotaAppService {

    private final SkuQuotaRepository skuQuotaRepository;

    private final SeckillActivityRepository activityRepository;

    public Mono<SkuQuota> create(long tenantId, long shopId, long activityId, SkuQuotaUpsertCommand command) {
        validate(command);
        return loadEditableActivity(activityId, tenantId, shopId)
                .flatMap(activity -> skuQuotaRepository.existsByActivityIdAndSkuId(activityId, command.skuId())
                        .flatMap(exists -> {
                            if (exists) {
                                throw new SeckillBusinessException(SeckillErrorCode.SKU_QUOTA_DUPLICATE,
                                        Map.<String, Object>of("skuId", command.skuId()));
                            }
                            SkuQuota quota = SkuQuota.create(IdWorker.getId(), tenantId, shopId, activityId,
                                    command.spuId(), command.skuId(), command.skuName(),
                                    command.currency() == null ? activity.getCurrency() : command.currency(),
                                    command.originPrice(), command.seckillPrice(), command.quotaTotal(),
                                    command.limitPerUserOrDefault(), command.sortNoOrDefault());
                            return skuQuotaRepository.insert(quota);
                        }))
                .doOnNext(created -> log.info("[SECKILL][SKU] 新增配额 activityId={} seckillSkuId={} skuId={} quotaTotal={}",
                        activityId, created.getId(), created.getSkuId(), created.getQuotaTotal()));
    }

    public Mono<List<SkuQuota>> listByActivity(long activityId, long tenantId, long shopId) {
        return loadEditableActivityView(activityId, tenantId, shopId)
                .flatMap(activity -> skuQuotaRepository.findByActivityId(activityId).collectList());
    }

    public Mono<SkuQuota> update(long skuQuotaId, long tenantId, SkuQuotaUpsertCommand command) {
        validate(command);
        return loadOwned(skuQuotaId, tenantId)
                .flatMap(current -> loadEditableActivity(current.getActivityId(), tenantId, current.getShopId())
                        .flatMap(activity -> {
                            SkuQuota next = current.updateConfiguration(command.skuName(),
                                    command.originPrice(), command.seckillPrice(), command.quotaTotal(),
                                    command.limitPerUserOrDefault(), command.sortNoOrDefault());
                            return skuQuotaRepository.update(next, current.getVersion())
                                    .flatMap(updated -> updated ? Mono.just(next)
                                            : Mono.error(new SeckillBusinessException(
                                            SeckillErrorCode.SKU_QUOTA_INVALID,
                                            Map.<String, Object>of("reason", "版本冲突，请刷新后重试"))));
                        }));
    }

    public Mono<SkuQuota> changeStatus(long skuQuotaId, long tenantId, long shopId, int status) {
        SkuQuotaStatus target = SkuQuotaStatus.of(status);
        return loadOwned(skuQuotaId, tenantId, shopId)
                .flatMap(current -> {
                    SkuQuota next = current.changedStatus(target);
                    if (next == current) {
                        return Mono.just(current);
                    }
                    return skuQuotaRepository.update(next, current.getVersion())
                            .flatMap(updated -> updated ? Mono.just(next)
                                    : Mono.error(new SeckillBusinessException(SeckillErrorCode.SKU_QUOTA_INVALID,
                                    Map.<String, Object>of("reason", "版本冲突，请刷新后重试"))));
                });
    }

    /**
     * 校验活动归属与可编辑状态（草稿/待开始）。
     */
    private Mono<SeckillActivity> loadEditableActivity(long activityId, long tenantId, long shopId) {
        return activityRepository.findById(activityId)
                .switchIfEmpty(Mono.error(new SeckillBusinessException(SeckillErrorCode.ACTIVITY_NOT_FOUND,
                        Map.<String, Object>of("activityId", activityId))))
                .doOnNext(activity -> {
                    activity.assertOwnership(tenantId, shopId);
                    activity.assertConfigurationEditable();
                });
    }

    /**
     * 查询场景：只校验归属，不限制状态（已发布活动也要能看配额）。
     */
    private Mono<SeckillActivity> loadEditableActivityView(long activityId, long tenantId, long shopId) {
        return activityRepository.findById(activityId)
                .switchIfEmpty(Mono.error(new SeckillBusinessException(SeckillErrorCode.ACTIVITY_NOT_FOUND,
                        Map.<String, Object>of("activityId", activityId))))
                .doOnNext(activity -> activity.assertOwnership(tenantId, shopId));
    }

    private Mono<SkuQuota> loadOwned(long skuQuotaId, long tenantId) {
        return skuQuotaRepository.findById(skuQuotaId)
                .switchIfEmpty(Mono.error(new SeckillBusinessException(SeckillErrorCode.SKU_QUOTA_NOT_FOUND,
                        Map.<String, Object>of("skuQuotaId", skuQuotaId))))
                .doOnNext(quota -> quota.assertOwnership(tenantId));
    }

    private Mono<SkuQuota> loadOwned(long skuQuotaId, long tenantId, long shopId) {
        return loadOwned(skuQuotaId, tenantId)
                .doOnNext(quota -> {
                    if (shopId > 0 && !Objects.equals(quota.getShopId(), shopId)) {
                        throw new SeckillBusinessException(SeckillErrorCode.SKU_QUOTA_NOT_FOUND,
                                Map.<String, Object>of("skuQuotaId", skuQuotaId));
                    }
                });
    }

    private static void validate(SkuQuotaUpsertCommand command) {
        if (command.skuId() == null || command.skuId() <= 0) {
            throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, "skuId", command.skuId());
        }
        if (command.spuId() == null || command.spuId() <= 0) {
            throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, "spuId", command.spuId());
        }
        if (command.skuName() == null || command.skuName().isBlank()) {
            throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, "skuName", command.skuName());
        }
        if (command.originPrice() == null || command.seckillPrice() == null || command.quotaTotal() == null) {
            throw SeckillBusinessException.of(SeckillErrorCode.SKU_QUOTA_INVALID, "quotaTotal/prices",
                    String.valueOf(command.quotaTotal()));
        }
    }
}
