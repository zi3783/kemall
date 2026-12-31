package com.kemall.seckill.purchase.application;

import com.kemall.seckill.api.contract.SeckillRequestStatus;
import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.error.SeckillErrorCode;
import com.kemall.seckill.purchase.application.dto.PurchaseResult;
import com.kemall.seckill.purchase.domain.model.BucketDeductOutcome;
import com.kemall.seckill.purchase.domain.model.PurchaseRequestRecord;
import com.kemall.seckill.purchase.domain.model.SeckillSkuSnapshot;
import com.kemall.seckill.purchase.domain.port.LimitQuotaPort;
import com.kemall.seckill.purchase.domain.port.PurchaseRequestStorePort;
import com.kemall.seckill.purchase.domain.port.SkuSnapshotPort;
import com.kemall.seckill.purchase.domain.port.StockBucketPort;
import com.kemall.seckill.purchase.domain.service.SeckillSalePolicy;
import com.kemall.seckill.security.SeckillPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;

/**
 * 抢购编排（应用层）。
 *
 * <p>只做流程编排：占位 → 业务校验 → 限购预占 → 逐桶扣减 → 确认 → 状态收敛。
 * 仓储、Key 命名、分片路由、TTL、Stream 字段等技术细节全部由端口实现方承担，
 * 本类不依赖任何 Redis / 数据库 / 配置类。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseAppService {

    private final SkuSnapshotPort skuSnapshotPort;

    private final PurchaseRequestStorePort requestStore;

    private final LimitQuotaPort limitQuotaPort;

    private final StockBucketPort stockBucketPort;

    /**
     * 发起抢购。
     */
    public Mono<PurchaseResult> purchase(SeckillPrincipal principal, String requestNo,
                                         long seckillSkuId, int quantity) {
        if (requestNo == null || requestNo.isBlank() || requestNo.length() > 64) {
            throw SeckillBusinessException.of(SeckillErrorCode.REQUEST_PARAM_INVALID, "Idempotency-Key", requestNo);
        }
        if (seckillSkuId <= 0) {
            throw SeckillBusinessException.of(SeckillErrorCode.REQUEST_PARAM_INVALID, "seckillSkuId", seckillSkuId);
        }
        int requestedQuantity = quantity <= 0 ? 1 : quantity;
        Instant now = Instant.now();
        return skuSnapshotPort.find(seckillSkuId)
                .flatMap(found -> found
                        .map(snapshot -> start(principal, requestNo, snapshot, requestedQuantity, now))
                        .orElseGet(() -> Mono.error(new SeckillBusinessException(
                                SeckillErrorCode.SECKILL_SKU_NOT_ON_SALE,
                                Map.<String, Object>of("seckillSkuId", seckillSkuId)))));
    }

    /**
     * 查询抢购结果（轮询与幂等回放共用）。
     */
    public Mono<PurchaseResult> query(String requestNo) {
        return requestStore.findStatus(requestNo)
                .flatMap(status -> {
                    if (status.isEmpty()) {
                        return Mono.error(new SeckillBusinessException(SeckillErrorCode.REQUEST_NOT_FOUND,
                                Map.<String, Object>of("requestNo", requestNo)));
                    }
                    SeckillRequestStatus current = status.get();
                    return requestStore.findRecord(requestNo)
                            .map(found -> found
                                    .map(requestRecord -> PurchaseResult.of(requestNo, current, requestRecord))
                                    .orElseGet(() -> PurchaseResult.of(requestNo, current, 0, 0, 0, null, null)));
                });
    }

    private Mono<PurchaseResult> start(SeckillPrincipal principal, String requestNo,
                                       SeckillSkuSnapshot snapshot, int quantity, Instant now) {
        SeckillSalePolicy.assertPurchasable(snapshot, quantity, now);
        return requestStore.claim(requestNo)
                .flatMap(claimed -> Boolean.TRUE.equals(claimed)
                        ? execute(principal, requestNo, snapshot, quantity)
                        : replay(requestNo, snapshot));
    }

    private Mono<PurchaseResult> execute(SeckillPrincipal principal, String requestNo,
                                         SeckillSkuSnapshot snapshot, int quantity) {
        PurchaseRequestRecord initial = new PurchaseRequestRecord(snapshot.activityId(), snapshot.seckillSkuId(),
                snapshot.skuId(), quantity, null, null, Instant.now());
        return requestStore.saveRecord(requestNo, initial)
                .then(limitQuotaPort.reserve(snapshot.activityId(), snapshot.seckillSkuId(), principal.userId(),
                        requestNo, quantity, snapshot.limitPerUser(), snapshot.endAt()))
                .flatMap(reserve -> reserve.reserved()
                        ? deductAndSettle(principal, requestNo, snapshot, quantity)
                        : rejectLimitExceeded(requestNo, initial));
    }

    private Mono<PurchaseResult> deductAndSettle(SeckillPrincipal principal, String requestNo,
                                                 SeckillSkuSnapshot snapshot, int quantity) {
        return stockBucketPort.nextBucketStart(snapshot.activityId(), snapshot.seckillSkuId(), snapshot.bucketCount())
                .flatMap(startBucket -> attemptBucket(principal, requestNo, snapshot, startBucket, 0, quantity))
                .flatMap(attempt -> {
                    if (attempt.outcome() == null) {
                        return settleSoldOut(principal, requestNo, snapshot);
                    }
                    return switch (attempt.outcome().status()) {
                        case SUCCESS, IDEMPOTENT -> settleSuccess(principal, requestNo, snapshot,
                                attempt.bucketId(), attempt.outcome().quantity());
                        case ABNORMAL -> settleAbnormal(principal, requestNo, snapshot);
                        case UNKNOWN -> Mono.error(new SeckillBusinessException(
                                SeckillErrorCode.REQUEST_RESULT_UNKNOWN,
                                Map.<String, Object>of("requestNo", requestNo)));
                        case INSUFFICIENT -> settleSoldOut(principal, requestNo, snapshot);
                    };
                });
    }

    /**
     * 逐桶尝试：是否换桶由领域规则决定，结果未知时停留在原桶。
     */
    private Mono<BucketAttempt> attemptBucket(SeckillPrincipal principal, String requestNo,
                                              SeckillSkuSnapshot snapshot, int startBucket, int index,
                                              int quantity) {
        int bucketCount = snapshot.bucketCount();
        if (index >= bucketCount) {
            return Mono.just(new BucketAttempt(-1, null));
        }
        int bucketId = (int) Math.floorMod((long) startBucket + index, (long) bucketCount);
        return stockBucketPort.deduct(snapshot, principal.userId(), requestNo, bucketId, quantity)
                .flatMap(outcome -> SeckillSalePolicy.shouldTryNextBucket(outcome)
                        ? attemptBucket(principal, requestNo, snapshot, startBucket, index + 1, quantity)
                        : Mono.just(new BucketAttempt(bucketId, outcome)));
    }

    private Mono<PurchaseResult> settleSuccess(SeckillPrincipal principal, String requestNo,
                                               SeckillSkuSnapshot snapshot, int bucketId, int actualQuantity) {
        return limitQuotaPort.confirm(snapshot.activityId(), snapshot.seckillSkuId(), principal.userId(),
                        requestNo, actualQuantity)
                .flatMap(confirmed -> {
                    PurchaseRequestRecord done = new PurchaseRequestRecord(snapshot.activityId(),
                            snapshot.seckillSkuId(), snapshot.skuId(), confirmed, bucketId, null, Instant.now());
                    return finish(requestNo, SeckillRequestStatus.SUCCEEDED, done)
                            .thenReturn(PurchaseResult.of(requestNo, SeckillRequestStatus.SUCCEEDED, done));
                });
    }

    private Mono<PurchaseResult> settleSoldOut(SeckillPrincipal principal, String requestNo,
                                               SeckillSkuSnapshot snapshot) {
        String message = SeckillErrorCode.SECKILL_SOLD_OUT.getMessage();
        PurchaseRequestRecord done = resultRecord(snapshot, 0, null, message);
        return limitQuotaPort.release(snapshot.activityId(), snapshot.seckillSkuId(), principal.userId(), requestNo)
                .then(finish(requestNo, SeckillRequestStatus.SOLD_OUT, done))
                .thenReturn(PurchaseResult.of(requestNo, SeckillRequestStatus.SOLD_OUT, done));
    }

    private Mono<PurchaseResult> settleAbnormal(SeckillPrincipal principal, String requestNo,
                                                SeckillSkuSnapshot snapshot) {
        String message = SeckillErrorCode.STOCK_BUCKET_ABNORMAL.getMessage();
        PurchaseRequestRecord done = resultRecord(snapshot, 0, null, message);
        return limitQuotaPort.release(snapshot.activityId(), snapshot.seckillSkuId(), principal.userId(), requestNo)
                .then(finish(requestNo, SeckillRequestStatus.FAILED, done))
                .then(Mono.error(new SeckillBusinessException(SeckillErrorCode.STOCK_BUCKET_ABNORMAL,
                        Map.<String, Object>of("requestNo", requestNo))));
    }

    private Mono<PurchaseResult> rejectLimitExceeded(String requestNo, PurchaseRequestRecord initial) {
        String message = SeckillErrorCode.SECKILL_LIMIT_EXCEEDED.getMessage();
        PurchaseRequestRecord done = initial.withResult(0, null, message);
        return finish(requestNo, SeckillRequestStatus.FAILED, done)
                .then(Mono.error(new SeckillBusinessException(SeckillErrorCode.SECKILL_LIMIT_EXCEEDED,
                        Map.<String, Object>of("requestNo", requestNo))));
    }

    /**
     * 幂等重放：仅终态返回结果，处理中返回 409。
     */
    private Mono<PurchaseResult> replay(String requestNo, SeckillSkuSnapshot snapshot) {
        return requestStore.findStatus(requestNo)
                .flatMap(status -> {
                    if (status.isEmpty()) {
                        return Mono.error(new SeckillBusinessException(SeckillErrorCode.REQUEST_NOT_FOUND,
                                Map.<String, Object>of("requestNo", requestNo)));
                    }
                    SeckillRequestStatus current = status.get();
                    return requestStore.findRecord(requestNo)
                            .flatMap(found -> {
                                if (found.isPresent()
                                        && found.get().seckillSkuId() > 0
                                        && found.get().seckillSkuId() != snapshot.seckillSkuId()) {
                                    return Mono.error(new SeckillBusinessException(
                                            SeckillErrorCode.REQUEST_IDEMPOTENT_CONFLICT,
                                            Map.<String, Object>of("requestNo", requestNo)));
                                }
                                if (current == SeckillRequestStatus.PROCESSING) {
                                    return Mono.error(new SeckillBusinessException(
                                            SeckillErrorCode.REQUEST_PROCESSING,
                                            Map.<String, Object>of("requestNo", requestNo)));
                                }
                                return Mono.just(found
                                        .map(requestRecord -> PurchaseResult.of(requestNo, current, requestRecord))
                                        .orElseGet(() -> PurchaseResult.of(requestNo, current,
                                                snapshot.seckillSkuId(), snapshot.skuId(), 0, null, null)));
                            });
                });
    }

    private Mono<Void> finish(String requestNo, SeckillRequestStatus status, PurchaseRequestRecord requestRecord) {
        return requestStore.saveRecord(requestNo, requestRecord)
                .then(requestStore.markStatus(requestNo, status))
                .doOnSuccess(ignored -> log.info("[SECKILL][PURCHASE] 请求结束 requestNo={} status={} quantity={} bucketId={}",
                        requestNo, status.code(), requestRecord.quantity(), requestRecord.bucketId()));
    }

    private static PurchaseRequestRecord resultRecord(SeckillSkuSnapshot snapshot, int quantity,
                                                      Integer bucketId, String message) {
        return new PurchaseRequestRecord(snapshot.activityId(), snapshot.seckillSkuId(), snapshot.skuId(),
                quantity, bucketId, message, Instant.now());
    }

    /**
     * 单次桶尝试结论；{@code outcome == null} 表示所有桶均已尝试且库存不足。
     */
    private record BucketAttempt(int bucketId, BucketDeductOutcome outcome) {
    }
}
