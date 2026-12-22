package com.kemall.aftersale.aftersale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.application.dto.AftersaleStartRefundCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleApplyResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 退款编排应用服务（店铺端手动发起 / 审核通过自动钩子）。
 *
 * <p>编排：幂等占位（独立事务）→ 本地事务发起（含 Trade createRefund 与
 * 同步成功推进）。同键同参重放返回最新订单视图，同键异参拒绝；Trade RPC 失败
 * 整体回滚，可接管重试（createRefund 幂等键 AFTERSALE-REFUND:{aftersaleNo}，
 * 重放首次结果，本地建记录按唯一键自愈）。</p>
 *
 * <p>自动钩子（仅退款 type=1 整单审核通过）使用固定幂等键
 * {@code AUTO-START-REFUND:{aftersaleNo}} 保证同一售后单只自动发起一次；
 * 失败不阻断审核结果，可由店铺端手动重新发起。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleRefundOrchestrationAppService {

    /** 审核通过自动发起的幂等键前缀（operation_type=START_REFUND 下唯一） */
    public static final String AUTO_START_REFUND_KEY_PREFIX = "AUTO-START-REFUND:";

    private final AftersaleOperationGate operationGate;

    private final AftersaleRefundOrchestrationTxService orchestrationTxService;

    private final AftersaleApplyTxService applyTxService;

    private final AftersaleOrderRepository orderRepository;

    private final ObjectMapper objectMapper;

    /**
     * 手动发起退款编排（店铺端，幂等）。
     */
    public AftersaleApplyResp startRefund(AftersaleStartRefundCommand command) {
        validate(command);
        AftersaleOperationGate.Outcome outcome = operationGate.prepare(command.tenantId(),
                command.shopId(), AftersaleOperation.TYPE_START_REFUND, command.idempotencyKey(),
                command.requestHash(), OperatorType.SHOP_STAFF, command.operatorId());

        if (outcome.decision() == AftersaleOperationGate.Decision.REPLAY) {
            return replay(command.tenantId(), outcome.aftersaleNo());
        }

        try {
            orchestrationTxService.execute(command, outcome.operation().getId());
            return currentView(command.tenantId(), command.aftersaleNo());
        } catch (AftersaleBusinessException e) {
            operationGate.markFailed(outcome.operation().getId(), String.valueOf(e.getCode()),
                    e.getMessage());
            throw e;
        }
    }

    /**
     * 审核通过自动发起退款编排（仅退款 type=1 整单通过后由审核服务调用）。
     *
     * <p>固定幂等键防重复自动发起；失败不抛出（不阻断审核结果），仅告警日志，
     * 店铺端可通过手动 start-refund 重新发起。</p>
     */
    public void autoStartRefundAfterAudit(long tenantId, long shopId, String aftersaleNo) {
        String idempotencyKey = AUTO_START_REFUND_KEY_PREFIX + aftersaleNo;
        try {
            AftersaleStartRefundCommand command = new AftersaleStartRefundCommand(
                    tenantId, shopId, null, aftersaleNo, idempotencyKey);
            AftersaleOperationGate.Outcome outcome = operationGate.prepare(tenantId, shopId,
                    AftersaleOperation.TYPE_START_REFUND, idempotencyKey, command.requestHash(),
                    OperatorType.SYSTEM, null);
            if (outcome.decision() == AftersaleOperationGate.Decision.REPLAY) {
                log.info("[AFTERSALE][REFUND] 自动退款编排已发起过（幂等重放跳过）aftersaleNo={}", aftersaleNo);
                return;
            }
            orchestrationTxService.execute(command, outcome.operation().getId());
            log.info("[AFTERSALE][REFUND] 审核通过自动发起退款编排完成 aftersaleNo={}", aftersaleNo);
        } catch (Exception e) {
            // 自动编排失败不阻断审核结果：主单停留在 20，店铺端可手动重试
            log.warn("[AFTERSALE][REFUND] 审核通过自动发起退款编排失败（可手动重试）"
                    + "aftersaleNo={}: {}", aftersaleNo, e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // 校验与视图
    // ------------------------------------------------------------------

    private void validate(AftersaleStartRefundCommand command) {
        if (command.aftersaleNo() == null || command.aftersaleNo().isBlank()
                || command.idempotencyKey() == null || command.idempotencyKey().isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "aftersaleNo/idempotencyKey required"));
        }
    }

    private AftersaleApplyResp replay(long tenantId, String aftersaleNo) {
        log.info("[AFTERSALE][REFUND] 退款编排请求幂等重放 aftersaleNo={}", aftersaleNo);
        return currentView(tenantId, aftersaleNo);
    }

    private AftersaleApplyResp currentView(long tenantId, String aftersaleNo) {
        AftersaleOrder order = orderRepository.findByAftersaleNo(tenantId, aftersaleNo)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", String.valueOf(aftersaleNo))));
        return applyTxService.toResp(order);
    }
}
