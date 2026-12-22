package com.kemall.account.account.application.support;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.AccountOperation;
import com.kemall.account.account.domain.model.OperationStatus;
import com.kemall.account.account.domain.model.TransactionType;
import com.kemall.account.account.domain.repository.AccountOperationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * 资金命令幂等裁决/占位支持（account_operation）。
 *
 * <p>裁决语义：</p>
 * <ul>
 *   <li>同键同参 + 成功 → REPLAY（直接返回 result_payload 中的首次结果）；</li>
 *   <li>同键同参 + 处理中且已超过接管阈值 → RETRY（刷新 created_at 认领后继续执行）；</li>
 *   <li>同键同参 + 处理中但仍在阈值内 → 53023（前序请求可能仍在执行）；</li>
 *   <li>同键同参 + 明确失败 → RETRY（可立即重新认领执行）；</li>
 *   <li>同键异参 → 53022（幂等键被复用于不同请求）；</li>
 *   <li>无记录 → PROCEED（写入处理中占位，REQUIRES_NEW 独立提交）。</li>
 * </ul>
 *
 * <p>account_operation 无租约列：处理中记录的 {@code created_at} 即最近一次认领时间，
 * 接管时刷新为当前时间（租约语义），从而并发接管只有一个请求成功（原子条件 UPDATE），
 * 崩溃遗留最长等待 {@code account.operation.takeover-after-seconds} 后可被接管。</p>
 *
 * <p>结论写入：{@link #markSuccess} 随调用方业务事务提交（避免「幂等成功但账未落」的
 * 中间态）；{@link #markFailed} 用 REQUIRES_NEW 独立落失败结论，且仅 处理中→失败，
 * 绝不覆盖并发赢家已写入的成功结论。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccountOperationGate {

    /** 处理中记录可被接管的超时阈值（秒） */
    @Value("${account.operation.takeover-after-seconds:60}")
    private long takeoverAfterSeconds;

    private final AccountOperationRepository operationRepository;

    /** 裁决结论 */
    public enum Decision {
        /** 重放首次成功结果 */
        REPLAY,
        /** 新执行（已写入处理中占位） */
        PROCEED,
        /** 接管重试（超时遗留或明确失败） */
        RETRY,
    }

    /**
     * 裁决结果。
     *
     * @param operation 幂等记录（REPLAY 时 resultPayload 为首次结果快照）
     */
    public record Outcome(Decision decision, AccountOperation operation) {

        public boolean replay() {
            return decision == Decision.REPLAY;
        }

        public String payload() {
            return operation == null ? null : operation.getResultPayload();
        }

        public Long transactionId() {
            return operation == null ? null : operation.getTransactionId();
        }
    }

    /**
     * 幂等裁决 + 占位（REQUIRES_NEW 独立提交：占位必须先于外部副作用落地）。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Outcome prepare(long tenantId, long shopId, long accountId, TransactionType operationType,
                           String idempotencyKey, String requestHash) {
        String key = IdempotencyKeys.required(idempotencyKey);
        LocalDateTime now = LocalDateTime.now();
        Optional<AccountOperation> existing = operationRepository.findByIdempotencyKey(tenantId,
                shopId, accountId, operationType, key);
        if (existing.isPresent()) {
            AccountOperation operation = existing.get();
            if (!requestHash.equals(operation.getRequestHash())) {
                throw new AccountBusinessException(AccountErrorCode.IDEMPOTENCY_CONFLICT,
                        Map.of("idempotencyKey", key,
                                "operationType", String.valueOf(operationType.code())));
            }
            if (operation.isSuccess()) {
                return new Outcome(Decision.REPLAY, operation);
            }
            if (operation.getStatus() == OperationStatus.FAILED) {
                if (!operationRepository.tryResumeFailed(operation.getId(), now)) {
                    throw inProgress(key);
                }
                log.info("[ACCOUNT][OPERATION] 失败结论同键重试 operationId={} type={}",
                        operation.getId(), operationType);
                return new Outcome(Decision.RETRY, operation);
            }
            LocalDateTime staleBefore = now.minusSeconds(takeoverAfterSeconds);
            if (!operationRepository.tryTakeover(operation.getId(), staleBefore, now)) {
                throw inProgress(key);
            }
            log.info("[ACCOUNT][OPERATION] 超时占位接管 operationId={} type={} takeoverAfterSeconds={}",
                    operation.getId(), operationType, takeoverAfterSeconds);
            return new Outcome(Decision.RETRY, operation);
        }

        AccountOperation operation = AccountOperation.processing(IdWorker.getId(), tenantId, shopId,
                accountId, operationType, key, requestHash, now);
        try {
            operationRepository.save(operation);
        } catch (DuplicateKeyException e) {
            // 并发同键：另一请求已抢占占位
            throw inProgress(key);
        }
        return new Outcome(Decision.PROCEED, operation);
    }

    /**
     * 标记成功（随调用方事务提交；接管重试最终成功允许 失败→成功）。
     *
     * @param resultPayload 首次结果快照（JSON），用于同键重放
     */
    @Transactional(rollbackFor = Exception.class)
    public void markSuccess(Long operationId, Long transactionId, String resultCode,
                            String resultMessage, String resultPayload) {
        if (operationId == null) {
            return;
        }
        operationRepository.markSuccess(operationId, transactionId, resultCode,
                truncate(resultMessage, 512), resultPayload, LocalDateTime.now());
    }

    /**
     * 标记明确失败（REQUIRES_NEW：主事务回滚后仍可独立落失败结论）。
     *
     * <p>仅 处理中→失败：并发接管场景下赢家已写成功结论时本更新空转，
     * 保证该键后续仍可 REPLAY。</p>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void markFailed(Long operationId, String resultCode, String resultMessage) {
        if (operationId == null) {
            return;
        }
        boolean updated = operationRepository.markFailedIfProcessing(operationId, resultCode,
                truncate(resultMessage, 512), LocalDateTime.now());
        if (!updated) {
            log.info("[ACCOUNT][OPERATION] 失败标记跳过（结论已被占用）operationId={}", operationId);
        }
    }

    private AccountBusinessException inProgress(String key) {
        return new AccountBusinessException(AccountErrorCode.OPERATION_IN_PROGRESS,
                Map.of("idempotencyKey", key));
    }

    private String truncate(String message, int maxLength) {
        if (message == null) {
            return null;
        }
        return message.length() <= maxLength ? message : message.substring(0, maxLength);
    }
}
