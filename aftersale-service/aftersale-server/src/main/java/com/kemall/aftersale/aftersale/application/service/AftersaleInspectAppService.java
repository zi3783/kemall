package com.kemall.aftersale.aftersale.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.application.dto.AftersaleInspectCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleInspectionResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.inspection.domain.model.AftersaleInspection;
import com.kemall.aftersale.inspection.domain.repository.InspectionRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Map;

/**
 * 验收登记应用服务（店铺端）。
 *
 * <p>编排：幂等占位（独立事务）→ 本地事务验收（含 Inventory 入库）。
 * 同键同参重放返回首执验收视图；同键异参拒绝；本地事务失败（含入库 RPC 失败
 * 整体回滚）可接管重试——入库以幂等键续跑不重复入库，验收记录按包裹轮次
 * 唯一键自愈。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleInspectAppService {

    /** 占位成功载荷键：验收记录 ID */
    private static final String PAYLOAD_KEY_INSPECTION_ID = "inspectionId";

    /** 占位成功载荷键：退货包裹单号 */
    private static final String PAYLOAD_KEY_RETURN_NO = "returnNo";

    /** 单轮验收明细上限（批量约定 ≤ 100） */
    private static final int MAX_ITEMS = 100;

    private final AftersaleOperationGate operationGate;

    private final AftersaleInspectTxService inspectTxService;

    private final InspectionRepository inspectionRepository;

    private final AftersaleOrderRepository orderRepository;

    private final ObjectMapper objectMapper;

    /**
     * 验收登记（幂等）。
     */
    public AftersaleInspectionResp inspect(AftersaleInspectCommand command) {
        validate(command);
        AftersaleOperationGate.Outcome outcome = operationGate.prepare(command.tenantId(),
                command.shopId(), AftersaleOperation.TYPE_INSPECT, command.idempotencyKey(),
                command.requestHash(), OperatorType.SHOP_STAFF, command.operatorId());

        if (outcome.decision() == AftersaleOperationGate.Decision.REPLAY) {
            return replay(command.tenantId(), command.shopId(), outcome.operation());
        }

        try {
            AftersaleInspectTxService.InspectionOutcome txOutcome =
                    inspectTxService.execute(command, outcome.operation().getId());
            return toResp(txOutcome.inspection(), txOutcome.order(), command.returnNo());
        } catch (AftersaleBusinessException e) {
            operationGate.markFailed(outcome.operation().getId(), String.valueOf(e.getCode()),
                    e.getMessage());
            throw e;
        }
    }

    // ------------------------------------------------------------------
    // 校验
    // ------------------------------------------------------------------

    private void validate(AftersaleInspectCommand command) {
        if (command.returnNo() == null || command.returnNo().isBlank()
                || command.inspectionRound() == null || command.inspectionRound() <= 0) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "returnNo/inspectionRound required"));
        }
        if (command.items() == null || command.items().isEmpty()
                || command.items().size() > MAX_ITEMS) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "inspection items 1..100 required"));
        }
        HashSet<Long> seen = new HashSet<>();
        for (AftersaleInspectCommand.Item item : command.items()) {
            if (item.aftersaleItemId() <= 0 || !seen.add(item.aftersaleItemId())
                    || item.receivedQty() < 0 || item.acceptedQty() < 0 || item.rejectedQty() < 0
                    || item.acceptedQty() + item.rejectedQty() != item.receivedQty()) {
                throw new AftersaleBusinessException(AftersaleErrorCode.INSPECTION_QTY_INVALID,
                        Map.of("aftersaleItemId", String.valueOf(item.aftersaleItemId())));
            }
        }
    }

    // ------------------------------------------------------------------
    // 重放与视图
    // ------------------------------------------------------------------

    private AftersaleInspectionResp replay(long tenantId, long shopId, AftersaleOperation operation) {
        long inspectionId = payloadLong(operation.getResultPayload(), PAYLOAD_KEY_INSPECTION_ID);
        String returnNo = payloadText(operation.getResultPayload(), PAYLOAD_KEY_RETURN_NO);
        AftersaleInspection inspection = inspectionRepository.findById(tenantId, shopId, inspectionId)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.INSPECTION_STATUS_INVALID,
                        Map.of("inspectionId", String.valueOf(inspectionId))));
        AftersaleOrder order = orderRepository.findById(tenantId, shopId, inspection.getAftersaleId())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("inspectionId", String.valueOf(inspectionId))));
        log.info("[AFTERSALE] 验收请求幂等重放 inspectionId={}", inspectionId);
        return toResp(inspection, order, returnNo);
    }

    /**
     * 验收视图（复用订单/包裹上下文）。
     */
    public AftersaleInspectionResp toResp(AftersaleInspection inspection, AftersaleOrder order,
                                          String returnNo) {
        return new AftersaleInspectionResp(
                inspection.getId(),
                order.getAftersaleNo(),
                returnNo,
                inspection.getInspectionRound(),
                inspection.getStatus().code(),
                order.getStatus().code(),
                inspection.getRemark(),
                inspection.getInspectedAt(),
                inspection.getItems().stream()
                        .map(item -> new AftersaleInspectionResp.Item(item.getAftersaleItemId(),
                                item.getReceivedQty(), item.getAcceptedQty(), item.getRejectedQty(),
                                item.getRejectReasonCode(), item.getRejectReason()))
                        .toList());
    }

    private long payloadLong(String payload, String key) {
        if (payload == null || payload.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                    Map.of("rule", "operation payload missing " + key));
        }
        try {
            JsonNode node = objectMapper.readTree(payload).path(key);
            if (node.isMissingNode() || !node.canConvertToLong()) {
                throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                        Map.of("rule", "operation payload missing " + key));
            }
            return node.asLong();
        } catch (AftersaleBusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                    Map.of("rule", "operation payload unreadable"));
        }
    }

    private String payloadText(String payload, String key) {
        if (payload == null || payload.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                    Map.of("rule", "operation payload missing " + key));
        }
        try {
            String value = objectMapper.readTree(payload).path(key).asText(null);
            if (value == null || value.isBlank()) {
                throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                        Map.of("rule", "operation payload missing " + key));
            }
            return value;
        } catch (AftersaleBusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.IDEMPOTENCY_CONFLICT,
                    Map.of("rule", "operation payload unreadable"));
        }
    }
}
