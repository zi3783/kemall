package com.kemall.aftersale.shipment.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleStatus;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleLogRepository;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.aftersale.outbox.domain.model.OutboxMessage;
import com.kemall.aftersale.outbox.domain.repository.OutboxRepository;
import com.kemall.aftersale.shipment.application.dto.ReturnLogisticsCallbackCommand;
import com.kemall.aftersale.shipment.domain.model.ReturnLogisticsTrack;
import com.kemall.aftersale.shipment.domain.model.ReturnShipment;
import com.kemall.aftersale.shipment.domain.model.ReturnShipmentStatus;
import com.kemall.aftersale.shipment.domain.repository.ReturnLogisticsTrackRepository;
import com.kemall.aftersale.shipment.domain.repository.ReturnShipmentRepository;
import com.kemall.common.contract.util.Digests;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 退货物流轨迹应用服务（服务商回调入口）。
 *
 * <p>验签由控制器前置完成。轨迹双幂等（provider_event_id / event_fingerprint），
 * 重复回调静默忽略。状态语义：SIGNED 触发签收推进（包裹 20→30，主单 50→60 待验收）；
 * EXCEPTION 标记包裹物流异常（20→40）；其余节点仅登记轨迹。</p>
 *
 * <p>加锁顺序：定位包裹（无锁）→ 主单+明细行锁 → 包裹行锁。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReturnLogisticsAppService {

    /** 轨迹节点：签收 */
    public static final String TRACK_SIGNED = "SIGNED";

    /** 轨迹节点：异常 */
    public static final String TRACK_EXCEPTION = "EXCEPTION";

    private final ReturnShipmentRepository shipmentRepository;

    private final ReturnLogisticsTrackRepository trackRepository;

    private final AftersaleOrderRepository orderRepository;

    private final AftersaleLogRepository logRepository;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final ObjectMapper objectMapper;

    /**
     * 处理物流回调（本地事务：轨迹落库 + 状态推进 + 事件）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void handleCallback(ReturnLogisticsCallbackCommand command) {
        if (isBlank(command.carrierCode()) || isBlank(command.trackingNo())
                || isBlank(command.description())) {
            throw new AftersaleBusinessException(AftersaleErrorCode.LOGISTICS_PAYLOAD_INVALID,
                    Map.of("rule", "carrierCode/trackingNo/description required"));
        }
        // 回调无租户上下文：按运单号定位包裹（不加锁），再按固定顺序加锁处理
        ReturnShipment located = shipmentRepository.findByCarrierTracking(
                        command.carrierCode().trim(), command.trackingNo().trim())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("carrierCode", command.carrierCode(),
                                "trackingNo", command.trackingNo())));

        ReturnLogisticsTrack track = ReturnLogisticsTrack.builder()
                .id(IdWorker.getId())
                .tenantId(located.getTenantId())
                .shopId(located.getShopId())
                .returnShipmentId(located.getId())
                .providerEventId(blankToNull(command.providerEventId()))
                .eventFingerprint(fingerprint(command))
                .trackStatus(command.trackStatus())
                .description(command.description().trim())
                .location(command.location())
                .occurredAt(command.occurredAt() == null ? LocalDateTime.now() : command.occurredAt())
                .receivedAt(LocalDateTime.now())
                .rawPayload(command.rawPayload())
                .build();
        // 双幂等唯一键兜底，重复回调静默忽略（仓储捕获 DuplicateKey）
        trackRepository.save(track);

        String trackStatus = command.trackStatus() == null ? "" : command.trackStatus().trim();
        if (TRACK_SIGNED.equalsIgnoreCase(trackStatus)) {
            advanceSigned(located);
        } else if (TRACK_EXCEPTION.equalsIgnoreCase(trackStatus)) {
            markAbnormal(located);
        }
        outboxImmediateTrigger.trigger();
        log.info("[AFTERSALE][LOGISTICS] 回调处理完成 returnNo={} trackStatus={}",
                located.getReturnNo(), trackStatus);
    }

    // ------------------------------------------------------------------
    // 状态推进
    // ------------------------------------------------------------------

    /**
     * 签收推进：包裹 20 运输中 → 30 已签收；主单 50 退货运输中 → 60 待验收。
     * 包裹已签收则幂等跳过（重复回调）。
     */
    private void advanceSigned(ReturnShipment located) {
        LocalDateTime now = LocalDateTime.now();
        // 固定加锁顺序：主单 → 明细 → 包裹
        AftersaleOrder order = orderRepository.findByIdForUpdate(located.getTenantId(),
                        located.getShopId(), located.getAftersaleId())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleId", String.valueOf(located.getAftersaleId()))));
        ReturnShipment shipment = shipmentRepository.findByIdForUpdate(located.getTenantId(),
                        located.getShopId(), located.getId())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("returnNo", located.getReturnNo())));

        if (shipment.getStatus() == ReturnShipmentStatus.SIGNED) {
            log.info("[AFTERSALE][LOGISTICS] 重复签收回调，跳过 returnNo={}", shipment.getReturnNo());
            return;
        }
        if (shipment.getStatus() != ReturnShipmentStatus.SHIPPING) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_STATUS_INVALID,
                    Map.of("returnNo", shipment.getReturnNo(),
                            "status", String.valueOf(shipment.getStatus().code())));
        }
        shipment.markSigned(now);
        shipmentRepository.update(shipment);

        if (order.getStatus() == AftersaleStatus.RETURN_SHIPPING) {
            order.transitionTo(AftersaleStatus.WAIT_INSPECTION, now);
            orderRepository.update(order);
            logRepository.save(AftersaleLog.of(IdWorker.getId(), order.getTenantId(), order.getShopId(),
                    order.getId(), AftersaleStatus.RETURN_SHIPPING.code(),
                    AftersaleStatus.WAIT_INSPECTION.code(), AftersaleOperation.TYPE_DISPATCH_RETURN,
                    OperatorType.SYSTEM, null,
                    "退货包裹 " + shipment.getReturnNo() + " 已签收，待验收", now));
        }

        outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_RETURN_SIGNED,
                OutboxMessage.EVENT_ID_PREFIX_RETURN_SIGNED + order.getAftersaleNo()
                        + ":" + shipment.getReturnNo(),
                order.getTenantId(), order.getShopId(), order.getId(), order.getAftersaleNo(),
                toJson(signedPayload(order, shipment))));
    }

    /**
     * 物流异常：包裹 20 运输中 → 40 物流异常（主单状态不变，人工协商处理）。
     */
    private void markAbnormal(ReturnShipment located) {
        ReturnShipment shipment = shipmentRepository.findByIdForUpdate(located.getTenantId(),
                        located.getShopId(), located.getId())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("returnNo", located.getReturnNo())));
        if (shipment.getStatus() == ReturnShipmentStatus.SHIPPING) {
            shipment.markAbnormal();
            shipmentRepository.update(shipment);
            log.info("[AFTERSALE][LOGISTICS] 包裹物流异常 returnNo={}", shipment.getReturnNo());
        }
    }

    // ------------------------------------------------------------------
    // 载荷
    // ------------------------------------------------------------------

    private String fingerprint(ReturnLogisticsCallbackCommand command) {
        String material = String.join("|",
                nullSafe(command.carrierCode()), nullSafe(command.trackingNo()),
                nullSafe(command.trackStatus()), nullSafe(command.description()),
                nullSafe(command.location()),
                command.occurredAt() == null ? "" : command.occurredAt().toString());
        return Digests.sha256Hex(material);
    }

    private Map<String, Object> signedPayload(AftersaleOrder order, ReturnShipment shipment) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("orderNo", order.getOrderNo());
        data.put("userId", order.getUserId());
        data.put("shopId", order.getShopId());
        data.put("status", order.getStatus().code());
        data.put("returnNo", shipment.getReturnNo());
        data.put("trackingNo", shipment.getTrackingNo());
        data.put("receivedAt", shipment.getReceivedAt() == null ? null
                : shipment.getReceivedAt().toString());
        return data;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "payload serialize failed"));
        }
    }
}
