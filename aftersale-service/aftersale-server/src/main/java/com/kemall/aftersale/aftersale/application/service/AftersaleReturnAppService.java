package com.kemall.aftersale.aftersale.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.application.dto.AftersaleDispatchCommand;
import com.kemall.aftersale.aftersale.application.dto.AftersaleReturnCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.controller.dto.ReturnShipmentResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.shipment.domain.repository.ReturnShipmentRepository;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Map;

/**
 * 退货包裹应用服务（消费者端：创建包裹 / 填写物流）。
 *
 * <p>两个命令各自幂等（TYPE_CREATE_RETURN / TYPE_DISPATCH_RETURN）：同键同参重放
 * 返回首执包裹视图，同键异参拒绝。本地事务失败可接管重试（建包裹为纯本地操作，
 * 事务原子性保证重跑不产生重复包裹）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleReturnAppService {

    /** 占位载荷键：退货包裹单号 */
    private static final String PAYLOAD_KEY_RETURN_NO = "returnNo";

    private final AftersaleOperationGate operationGate;

    private final AftersaleReturnTxService returnTxService;

    private final ReturnShipmentRepository shipmentRepository;

    private final AftersaleOrderRepository orderRepository;

    private final ObjectMapper objectMapper;

    /**
     * 创建退货包裹（幂等）。
     */
    public ReturnShipmentResp createReturn(AftersaleReturnCommand command) {
        validateCreate(command);
        command = resolveShopId(command, command.aftersaleNo(), command.userId());
        AftersaleOperationGate.Outcome outcome = operationGate.prepare(command.tenantId(),
                command.shopId(), AftersaleOperation.TYPE_CREATE_RETURN, command.idempotencyKey(),
                command.requestHash(), OperatorType.CONSUMER, command.userId());

        if (outcome.decision() == AftersaleOperationGate.Decision.REPLAY) {
            return replay(outcome.operation(), command.tenantId());
        }

        try {
            return returnTxService.createReturn(command, outcome.operation().getId());
        } catch (AftersaleBusinessException e) {
            operationGate.markFailed(outcome.operation().getId(), String.valueOf(e.getCode()),
                    e.getMessage());
            throw e;
        }
    }

    /**
     * 填写退货物流（幂等）。
     */
    public ReturnShipmentResp dispatch(AftersaleDispatchCommand command) {
        validateDispatch(command);
        command = resolveShopId(command, command.aftersaleNo(), command.userId());
        AftersaleOperationGate.Outcome outcome = operationGate.prepare(command.tenantId(),
                command.shopId(), AftersaleOperation.TYPE_DISPATCH_RETURN, command.idempotencyKey(),
                command.requestHash(), OperatorType.CONSUMER, command.userId());

        if (outcome.decision() == AftersaleOperationGate.Decision.REPLAY) {
            return replay(outcome.operation(), command.tenantId());
        }

        try {
            return returnTxService.dispatch(command, outcome.operation().getId());
        } catch (AftersaleBusinessException e) {
            operationGate.markFailed(outcome.operation().getId(), String.valueOf(e.getCode()),
                    e.getMessage());
            throw e;
        }
    }

    // ------------------------------------------------------------------
    // 定位与校验
    // ------------------------------------------------------------------

    /**
     * 定位售后单回填 shopId（请求不携带店铺上下文；归属校验防越权枚举）。
     */
    private AftersaleReturnCommand resolveShopId(AftersaleReturnCommand command,
                                                 String aftersaleNo, long userId) {
        var order = orderRepository.findByAftersaleNo(command.tenantId(), aftersaleNo)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", String.valueOf(aftersaleNo))));
        if (!order.getUserId().equals(userId)) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_OWNERSHIP_INVALID,
                    Map.of("aftersaleNo", String.valueOf(aftersaleNo)));
        }
        return command.withShopId(order.getShopId());
    }

    private AftersaleDispatchCommand resolveShopId(AftersaleDispatchCommand command,
                                                   String aftersaleNo, long userId) {
        var order = orderRepository.findByAftersaleNo(command.tenantId(), aftersaleNo)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", String.valueOf(aftersaleNo))));
        if (!order.getUserId().equals(userId)) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_OWNERSHIP_INVALID,
                    Map.of("aftersaleNo", String.valueOf(aftersaleNo)));
        }
        return command.withShopId(order.getShopId());
    }

    private void validateCreate(AftersaleReturnCommand command) {
        assertTenant(command.tenantId());
        if (command.aftersaleNo() == null || command.aftersaleNo().isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "aftersaleNo required"));
        }
        // 编码与运单号必须同时提供或同时为空
        boolean hasCarrier = command.carrierCode() != null && !command.carrierCode().isBlank();
        boolean hasTracking = command.trackingNo() != null && !command.trackingNo().isBlank();
        if (hasCarrier != hasTracking) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_CARRIER_FIELDS_INVALID,
                    Map.of("aftersaleNo", command.aftersaleNo()));
        }
        HashSet<Long> seen = new HashSet<>();
        for (AftersaleReturnCommand.Item item : command.items()) {
            if (item.aftersaleItemId() <= 0 || item.returnQty() <= 0
                    || !seen.add(item.aftersaleItemId())) {
                throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_ITEM_INVALID,
                        Map.of("aftersaleItemId", String.valueOf(item.aftersaleItemId())));
            }
        }
    }

    private void validateDispatch(AftersaleDispatchCommand command) {
        assertTenant(command.tenantId());
        if (command.aftersaleNo() == null || command.aftersaleNo().isBlank()
                || command.returnNo() == null || command.returnNo().isBlank()
                || command.carrierCode() == null || command.carrierCode().isBlank()
                || command.trackingNo() == null || command.trackingNo().isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_CARRIER_FIELDS_INVALID,
                    Map.of("rule", "aftersaleNo/returnNo/carrierCode/trackingNo required"));
        }
    }

    /**
     * 租户入参校验：消费者令牌不携带租户上下文，tenantId 由调用方传入。
     */
    private void assertTenant(long tenantId) {
        if (tenantId <= 0) {
            throw new BusinessException(ErrorCodes.TENANT_REQUIRED);
        }
    }

    // ------------------------------------------------------------------
    // 重放
    // ------------------------------------------------------------------
    private ReturnShipmentResp replay(AftersaleOperation operation, long tenantId) {
        String returnNo = payloadKey(operation.getResultPayload(), PAYLOAD_KEY_RETURN_NO);
        ReturnShipmentResp resp = shipmentRepository.findByReturnNo(tenantId, returnNo)
                .map(returnTxService::toResp)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("returnNo", String.valueOf(returnNo))));
        log.info("[AFTERSALE] 退货包裹请求幂等重放 returnNo={}", returnNo);
        return resp;
    }

    private String payloadKey(String payload, String key) {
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
