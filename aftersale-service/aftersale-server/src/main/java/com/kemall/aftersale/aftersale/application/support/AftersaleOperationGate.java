package com.kemall.aftersale.aftersale.application.support;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.operation.domain.repository.AftersaleOperationRepository;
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
 * 售后命令幂等裁决/占位支持（aftersale_operation）。
 *
 * <p>裁决语义：</p>
 * <ul>
 *   <li>同键同参 + 成功 → REPLAY（重放首执结果）；</li>
 *   <li>同键同参 + 处理中/明确失败 → RETRY（先抢认领租约 claim_until，抢到才接管；
 *       aftersaleNo 从占位载荷恢复，外部副作用按 aftersaleNo 幂等续跑，
 *       本地建单按售后单号唯一键自愈）；</li>
 *   <li>同键异参 → CONFLICT（拒绝）；</li>
 *   <li>无记录 → PROCEED（生成新售后单号并写入处理中占位 + 租约，REQUIRES_NEW 独立提交）。</li>
 * </ul>
 *
 * <p>并发防护双层：PROCEED 同键并发由 uk_tenant_operation_idempotency 兜底（抢不到
 * 占位的请求收到处理中提示）；RETRY 接管并发由认领租约互斥（claim_until 未过期的
 * 更新 affected=0，重复接管请求收到处理中提示）——防止两个请求同时进入重试分支
 * 双执行。崩溃遗留最长等待租约过期后接管。</p>
 *
 * <p>结论写入条件化：markFailed 仅 处理中→失败，绝不覆盖已成功结论（并发接管输家
 * 不得抹掉赢家 SUCCESS，否则该键永久无法 REPLAY）；markSuccess 无条件写入并清空租约
 * （接管重试最终成功允许 失败→成功）。业务执行超租约期的极端情况由业务行锁 + 状态机
 * + 唯一键兜底：输家回滚且其 markFailed 空转。</p>
 *
 * <p>占位必须先于外部 RPC 独立提交：这样「RPC 已生效、本地事务失败」的崩溃遗留
 * 可由下一请求以同一售后单号接管，Trade 占用不会泄漏。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AftersaleOperationGate {

    /** 售后单号前缀（AS + 雪花ID） */
    public static final String AFTERSALE_NO_PREFIX = "AS";

    /** 处理中占位载荷键：售后单号 */
    private static final String PAYLOAD_KEY_AFTERSALE_NO = "aftersaleNo";

    private final AftersaleOperationRepository operationRepository;

    private final ObjectMapper objectMapper;

    /** RETRY 认领租约（秒）：须大于最坏业务事务耗时（含 RPC），防执行期被并发二次接管 */
    @Value("${aftersale.operation.claim-lease-seconds:60}")
    private int claimLeaseSeconds;

    /** 裁决结论 */
    public enum Decision {
        /** 重放成功结果 */
        REPLAY,
        /** 新执行（已占位，新售后单号） */
        PROCEED,
        /** 接管重试（恢复原售后单号继续） */
        RETRY,
    }

    /** 裁决结果（CONFLICT / IN_PROGRESS 以异常表达） */
    public record Outcome(Decision decision, AftersaleOperation operation, String aftersaleNo) {
    }

    /**
     * 幂等裁决 + 占位（REQUIRES_NEW 独立提交，先于外部 RPC）。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public Outcome prepare(long tenantId, long shopId, String operationType, String idempotencyKey,
                           String requestHash, OperatorType operatorType, Long operatorId) {
        LocalDateTime now = LocalDateTime.now();
        Optional<AftersaleOperation> existing =
                operationRepository.findByIdempotencyKey(tenantId, operationType, idempotencyKey);
        if (existing.isPresent()) {
            AftersaleOperation operation = existing.get();
            if (!requestHash.equals(operation.getRequestHash())) {
                throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                        operation.conflictContext());
            }
            if (operation.isSuccess()) {
                return new Outcome(Decision.REPLAY, operation,
                        aftersaleNoFromPayload(operation.getResultPayload()));
            }
            // 处理中（崩溃遗留可接管）/ 明确失败（可换结果重试）：先抢认领租约，
            // 抢到才接管——防止前序请求仍在执行时并发二次接管双执行
            boolean claimed = operationRepository.tryClaim(operation.getId(),
                    now.plusSeconds(claimLeaseSeconds), now);
            if (!claimed) {
                throw new AftersaleBusinessException(AftersaleErrorCode.OPERATION_IN_PROGRESS,
                        Map.of("idempotencyKey", String.valueOf(idempotencyKey)));
            }
            String aftersaleNo = aftersaleNoFromPayload(operation.getResultPayload());
            log.info("[AFTERSALE][OPERATION] 幂等接管重试 operationId={} type={} aftersaleNo={} leaseSeconds={}",
                    operation.getId(), operationType, aftersaleNo, claimLeaseSeconds);
            return new Outcome(Decision.RETRY, operation, aftersaleNo);
        }

        String aftersaleNo = AFTERSALE_NO_PREFIX + IdWorker.getId();
        AftersaleOperation operation = AftersaleOperation.processing(IdWorker.getId(), tenantId, shopId,
                null, operationType, idempotencyKey, requestHash, operatorType, operatorId);
        operation.setResultPayload(toJson(Map.of(PAYLOAD_KEY_AFTERSALE_NO, aftersaleNo)));
        // 新占位即持有租约：业务执行期内并发同键请求在 RETRY 分支抢不到租约
        operation.setClaimUntil(now.plusSeconds(claimLeaseSeconds));
        try {
            operationRepository.save(operation);
        } catch (DuplicateKeyException e) {
            // 并发同键：另一请求已抢占占位，本轮提示稍后重试
            throw new AftersaleBusinessException(AftersaleErrorCode.OPERATION_IN_PROGRESS,
                    Map.of("idempotencyKey", String.valueOf(idempotencyKey)));
        }
        return new Outcome(Decision.PROCEED, operation, aftersaleNo);
    }

    /**
     * 标记成功（默认传播：调用方在本地事务内调用时随事务一起提交，避免
     * 「operation 成功但业务未落」的中间态）。无条件写入结论并清空认领租约
     * （接管重试最终成功允许 失败→成功）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void markSuccess(Long operationId, Long aftersaleId, String resultPayload) {
        operationRepository.markSuccess(operationId, aftersaleId, resultPayload, LocalDateTime.now());
    }

    /**
     * 标记明确失败（REQUIRES_NEW：主事务回滚后仍可独立落失败结论，调用方可换键重试）。
     *
     * <p>条件更新（仅 处理中→失败）：并发接管场景下赢家已写成功结论时本更新空转，
     * 绝不覆盖成功——保证该键后续重试可 REPLAY 而非永久失败循环。</p>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void markFailed(Long operationId, String resultCode, String resultMessage) {
        boolean updated = operationRepository.markFailedIfProcessing(operationId, resultCode,
                truncate(resultMessage), LocalDateTime.now());
        if (!updated) {
            log.info("[AFTERSALE][OPERATION] 失败标记跳过（结论已被占用，如并发赢家已成功）operationId={}",
                    operationId);
        }
    }

    private String aftersaleNoFromPayload(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                    Map.of("rule", "operation payload missing aftersaleNo"));
        }
        try {
            JsonNode node = objectMapper.readTree(payload);
            String aftersaleNo = node.path(PAYLOAD_KEY_AFTERSALE_NO).asText(null);
            if (aftersaleNo == null || aftersaleNo.isBlank()) {
                throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                        Map.of("rule", "operation payload missing aftersaleNo"));
            }
            return aftersaleNo;
        } catch (AftersaleBusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                    Map.of("rule", "operation payload unreadable"));
        }
    }

    private String toJson(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                    Map.of("rule", "operation payload serialize failed"));
        }
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
