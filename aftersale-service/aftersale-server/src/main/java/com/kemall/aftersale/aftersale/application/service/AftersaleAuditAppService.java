package com.kemall.aftersale.aftersale.application.service;

import com.kemall.aftersale.aftersale.application.dto.AftersaleAuditCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleApplyResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleType;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.audit.domain.model.AuditResult;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * 售后审核应用服务（店铺端）。
 *
 * <p>编排：幂等占位（独立事务）→ 本地事务审核（含拒绝时 Trade 释放占用）→
 * 仅退款（type=1）整单通过后的事务提交回调退款编排服务自动发起（固定幂等键，
 * 失败不阻断审核结果，店铺端可手动重试）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleAuditAppService {

    /** 单轮审核明细上限（批量约定 ≤ 100） */
    private static final int MAX_ITEMS = 100;

    private final AftersaleOperationGate operationGate;

    private final AftersaleAuditTxService auditTxService;

    private final AftersaleApplyTxService applyTxService;

    private final AftersaleOrderRepository orderRepository;

    private final AftersaleRefundOrchestrationAppService refundOrchestrationAppService;

    /**
     * 审核售后单（幂等：同键同参重放返回最新订单视图，同键异参拒绝）。
     */
    public AftersaleApplyResp audit(AftersaleAuditCommand command) {
        validate(command);
        AftersaleOperationGate.Outcome outcome = operationGate.prepare(command.tenantId(),
                command.shopId(), AftersaleOperation.TYPE_AUDIT, command.idempotencyKey(),
                command.requestHash(), OperatorType.SHOP_STAFF, command.operatorId());

        if (outcome.decision() == AftersaleOperationGate.Decision.REPLAY) {
            return replay(command.tenantId(), outcome.aftersaleNo());
        }

        try {
            AftersaleAuditTxService.AuditOutcome auditOutcome =
                    auditTxService.execute(command, outcome.operation().getId());
            // 仅退款（type=1）整单审核通过：事务已提交，自动发起退款编排（不阻断审核结果）
            if (auditOutcome.auditCompleted()
                    && auditOutcome.order().getType() == AftersaleType.REFUND_ONLY) {
                refundOrchestrationAppService.autoStartRefundAfterAudit(command.tenantId(),
                        command.shopId(), auditOutcome.order().getAftersaleNo());
            }
            return currentView(command.tenantId(), outcome.aftersaleNo());
        } catch (AftersaleBusinessException e) {
            operationGate.markFailed(outcome.operation().getId(), String.valueOf(e.getCode()),
                    e.getMessage());
            throw e;
        }
    }

    // ------------------------------------------------------------------
    // 校验
    // ------------------------------------------------------------------

    private void validate(AftersaleAuditCommand command) {
        if (command.aftersaleNo() == null || command.aftersaleNo().isBlank()
                || command.auditRound() == null || command.auditRound() <= 0) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "aftersaleNo/auditRound required"));
        }
        AuditResult result = AuditResult.fromCode(command.result());
        if (result == null || result == AuditResult.SUPPLEMENT_REQUIRED) {
            // V1 仅支持通过/拒绝（补充材料预留，不改变状态）
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("result", String.valueOf(command.result())));
        }
        List<AftersaleAuditCommand.Item> items = command.items();
        if (result == AuditResult.APPROVED) {
            if (items == null || items.isEmpty() || items.size() > MAX_ITEMS) {
                throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                        Map.of("rule", "approve items 1..100 required"));
            }
            HashSet<Long> seen = new HashSet<>();
            for (AftersaleAuditCommand.Item item : items) {
                if (item.aftersaleItemId() <= 0 || item.approvedQty() <= 0
                        || !seen.add(item.aftersaleItemId())
                        || (item.approvedAmount() != null && item.approvedAmount() < 0)) {
                    throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                            Map.of("aftersaleItemId", String.valueOf(item.aftersaleItemId())));
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 视图
    // ------------------------------------------------------------------

    private AftersaleApplyResp replay(long tenantId, String aftersaleNo) {
        log.info("[AFTERSALE] 审核请求幂等重放 aftersaleNo={}", aftersaleNo);
        return currentView(tenantId, aftersaleNo);
    }

    private AftersaleApplyResp currentView(long tenantId, String aftersaleNo) {
        AftersaleOrder order = orderRepository.findByAftersaleNo(tenantId, aftersaleNo)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", String.valueOf(aftersaleNo))));
        return applyTxService.toResp(order);
    }
}
