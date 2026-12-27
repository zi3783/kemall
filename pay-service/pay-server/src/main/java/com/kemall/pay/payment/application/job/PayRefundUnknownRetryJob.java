package com.kemall.pay.payment.application.job;

import com.kemall.pay.payment.application.service.PayRefundAppService;
import com.kemall.pay.payment.domain.model.Refund;
import com.kemall.pay.payment.domain.model.RefundStatus;
import com.kemall.pay.payment.domain.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 退款未知结果收敛任务（consumer 侧有限重投的兜底通道）。
 *
 * <p>背景：退款请求由 Kafka 消费驱动，结果未知（{@code refund.status=5}）时消费者直接提交位点
 * （避免毒消息阻塞分区），由本任务按扫描周期重放通道执行：新建 attempt 重跑 →
 * 结果落库并在成功/失败时补发 {@code REFUND_RESULT} 事件，Trade 侧据此推进终态。</p>
 *
 * <p>并发控制：Redisson 分布式锁 {@code pay:job:refund-unknown-retry} 保证多实例单轮互斥；
 * 单笔退款以 refund 行锁串行化，重复执行安全。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PayRefundUnknownRetryJob {

    private static final String LOCK_KEY = "pay:job:refund-unknown-retry";

    private final RedissonClient redissonClient;

    private final RefundRepository refundRepository;

    private final PayRefundAppService payRefundAppService;

    @Value("${pay.refund.unknown-retry.batch-size:20}")
    private int batchSize;

    @Scheduled(fixedDelayString = "${pay.refund.unknown-retry-interval-millis:60000}", initialDelay = 60_000)
    public void schedule() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean locked;
        try {
            locked = lock.tryLock(0, 120_000, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!locked) {
            return;
        }
        try {
            retryUnknown();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void retryUnknown() {
        List<Refund> candidates = refundRepository.findByStatus(RefundStatus.UNKNOWN.code(), batchSize);
        if (candidates.isEmpty()) {
            return;
        }
        int converged = 0;
        for (Refund refund : candidates) {
            try {
                if (payRefundAppService.retryUnknownRefund(refund.getRefundNo()) != null) {
                    converged++;
                }
            } catch (Exception e) {
                log.error("[PAY][REFUND] 未知结果收敛失败 refundNo={}", refund.getRefundNo(), e);
            }
        }
        log.info("[PAY][REFUND] 未知结果收敛轮次结束 candidates={} converged={}",
                candidates.size(), converged);
    }
}
