package com.kemall.seckill.purchase.domain.port;

import com.kemall.seckill.api.contract.SeckillRequestStatus;
import com.kemall.seckill.purchase.domain.model.PurchaseRequestRecord;
import reactor.core.publisher.Mono;

import java.util.Optional;

/**
 * 抢购请求存储端口：占位、状态流转、业务明细读写。
 *
 * <p>{@link #claim(String)} 必须原子（不存在才创建），用于同一请求号的并发去重。</p>
 */
public interface PurchaseRequestStorePort {

    /**
     * 占位创建「处理中」请求状态。
     *
     * @return true 表示本次占位成功，false 表示请求号已存在
     */
    Mono<Boolean> claim(String requestNo);

    Mono<Optional<SeckillRequestStatus>> findStatus(String requestNo);

    Mono<Void> markStatus(String requestNo, SeckillRequestStatus status);

    Mono<Void> saveRecord(String requestNo, PurchaseRequestRecord requestRecord);

    Mono<Optional<PurchaseRequestRecord>> findRecord(String requestNo);
}
