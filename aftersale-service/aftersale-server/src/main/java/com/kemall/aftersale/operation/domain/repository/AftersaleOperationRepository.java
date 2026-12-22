package com.kemall.aftersale.operation.domain.repository;

import com.kemall.aftersale.operation.domain.model.AftersaleOperation;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 售后命令幂等记录仓储端口。
 *
 * <p>结论写入（成功/失败）与认领租约全部走条件更新，不走通用 updateById：
 * 并发接管场景下必须保证「失败标记绝不覆盖成功结论」与「租约抢占原子互斥」。</p>
 */
public interface AftersaleOperationRepository {

    void save(AftersaleOperation operation);

    /**
     * 按幂等键查询（同键裁决）。
     */
    Optional<AftersaleOperation> findByIdempotencyKey(long tenantId, String operationType,
                                                      String idempotencyKey);

    /**
     * 抢认领租约（RETRY 接管互斥）：仅 claim_until 为 NULL 或已过期时可抢占。
     *
     * <p>并发同键请求同时抢占时由行级原子 UPDATE 保证仅一方 affected=1。</p>
     *
     * @return true = 抢到（本请求获得接管执行权）
     */
    boolean tryClaim(long id, LocalDateTime claimUntil, LocalDateTime now);

    /**
     * 标记成功：无条件写入结论（失败→成功允许，接管重试最终成功）并清空认领租约。
     */
    boolean markSuccess(long id, Long aftersaleId, String resultPayload, LocalDateTime now);

    /**
     * 条件标记失败：仅 处理中 → 明确失败（绝不覆盖已成功结论），同时清空认领租约。
     *
     * @return false = 结论已被占用（如并发赢家已写成功），本次跳过
     */
    boolean markFailedIfProcessing(long id, String resultCode, String resultMessage,
                                   LocalDateTime now);
}
