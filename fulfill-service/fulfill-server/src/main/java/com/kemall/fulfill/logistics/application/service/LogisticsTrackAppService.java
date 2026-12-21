package com.kemall.fulfill.logistics.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrder;
import com.kemall.fulfill.fulfillment.domain.model.Shipment;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentStatus;
import com.kemall.fulfill.fulfillment.domain.repository.FulfillmentOrderRepository;
import com.kemall.fulfill.fulfillment.domain.repository.ShipmentRepository;
import com.kemall.fulfill.fulfillment.application.service.ShipmentReceiveAppService;
import com.kemall.fulfill.logistics.application.dto.LogisticsCallbackCommand;
import com.kemall.fulfill.logistics.application.dto.LogisticsTrackCreateCommand;
import com.kemall.fulfill.logistics.domain.gateway.LogisticsProviderEvent;
import com.kemall.fulfill.logistics.domain.gateway.LogisticsProviderGateway;
import com.kemall.fulfill.logistics.domain.gateway.LogisticsProviderQuery;
import com.kemall.fulfill.logistics.domain.model.LogisticsTrack;
import com.kemall.fulfill.logistics.domain.model.LogisticsTrackSource;
import com.kemall.fulfill.logistics.domain.model.LogisticsTrackStatus;
import com.kemall.fulfill.logistics.domain.repository.LogisticsTrackRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 物流轨迹应用服务：手工录入 / 主动同步 / 服务商回调三个入口共用同一套落库与状态推进。
 *
 * <p>轨迹幂等：uk(tenant_id, carrier_code, provider_event_id)，服务商未提供事件 ID 时
 * 使用规范化事件指纹；重复事件静默跳过，不报错。包裹状态只做单向推进
 * （30 已发货 → 40 运输中 → 50 派送中），异常节点只把包裹标记为 70，签收由签收服务处理。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LogisticsTrackAppService {

    private final FulfillmentOrderRepository fulfillmentOrderRepository;

    private final ShipmentRepository shipmentRepository;

    private final LogisticsTrackRepository logisticsTrackRepository;

    private final LogisticsProviderGateway logisticsProviderGateway;

    private final ShipmentReceiveAppService shipmentReceiveAppService;

    /**
     * 店铺手工录入轨迹（source_type = 3）。
     */
    @Transactional(rollbackFor = Exception.class)
    public LogisticsTrack recordManual(LogisticsTrackCreateCommand command) {
        LogisticsTrackStatus trackStatus = LogisticsTrackStatus.fromCode(command.trackStatus());
        requireDescription(command.trackDescription());
        Shipment shipment = requireShipmentForUpdate(command.tenantId(), command.shopId(),
                command.fulfillmentNo(), command.shipmentNo());
        LogisticsTrack track = LogisticsTrack.create(IdWorker.getId(), shipment.getTenantId(),
                shipment.getShopId(), shipment.getId(), shipment.getCarrierCode(), shipment.getTrackingNo(),
                null, trackStatus.code(), command.trackDescription().trim(), command.location(),
                occurredAtOrDefault(command.occurredAt()), LogisticsTrackSource.MANUAL, null);
        persistIfAbsent(track);
        advanceShipmentStatus(shipment, trackStatus);
        log.info("[FULFILL][LOGISTICS] 手工录入轨迹 shipmentNo={} trackStatus={}",
                shipment.getShipmentNo(), trackStatus.code());
        return track;
    }

    /**
     * 主动查询物流服务商并落库新轨迹（source_type = 2），返回本轮新增的轨迹。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<LogisticsTrack> sync(long tenantId, long shopId, String fulfillmentNo, String shipmentNo) {
        Shipment shipment = requireShipmentForUpdate(tenantId, shopId, fulfillmentNo, shipmentNo);
        if (isBlank(shipment.getCarrierCode()) || isBlank(shipment.getTrackingNo())) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_STATUS_INVALID,
                    Map.of("shipmentNo", shipmentNo, "reason", "shipment has no tracking number"));
        }
        List<LogisticsProviderEvent> events = queryProvider(shipment).stream()
                .sorted(Comparator.comparing(LogisticsProviderEvent::occurredAt,
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
        List<LogisticsTrack> created = new ArrayList<>();
        ShipmentStatus current = shipment.getStatus();
        ShipmentStatus target = current;
        for (LogisticsProviderEvent event : events) {
            LogisticsTrackStatus trackStatus = LogisticsTrackStatus.fromCode(event.trackStatus());
            requireDescription(event.trackDescription());
            LogisticsTrack track = LogisticsTrack.create(IdWorker.getId(), shipment.getTenantId(),
                    shipment.getShopId(), shipment.getId(), shipment.getCarrierCode(), shipment.getTrackingNo(),
                    event.providerEventId(), trackStatus.code(), event.trackDescription().trim(),
                    event.location(), occurredAtOrDefault(event.occurredAt()),
                    LogisticsTrackSource.QUERY, null);
            if (persistIfAbsent(track)) {
                created.add(track);
            }
            if (trackStatus != LogisticsTrackStatus.SIGNED
                    && trackStatus.targetStatus().code() > target.code()) {
                target = trackStatus.targetStatus();
            }
        }
        // 多条节点合并为一次状态推进（只允许单向前进，避免多次乐观锁更新）
        if (target.code() > current.code()) {
            shipment.setStatus(target);
            shipmentRepository.update(shipment);
            log.info("[FULFILL][LOGISTICS] 包裹状态推进 shipmentNo={} {} -> {}",
                    shipment.getShipmentNo(), current.code(), target.code());
        }
        log.info("[FULFILL][LOGISTICS] 主动同步轨迹 shipmentNo={} events={} created={}",
                shipment.getShipmentNo(), events.size(), created.size());
        return created;
    }

    /**
     * 物流服务商回调（source_type = 1）：验签由控制器前置完成，这里只做幂等落库与状态推进。
     */
    @Transactional(rollbackFor = Exception.class)
    public void handleCallback(LogisticsCallbackCommand command) {
        if (isBlank(command.carrierCode()) || isBlank(command.trackingNo())) {
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PAYLOAD_INVALID,
                    Map.of("rule", "carrierCode and trackingNo required"));
        }
        LogisticsTrackStatus trackStatus = LogisticsTrackStatus.fromCode(command.trackStatus());
        requireDescription(command.trackDescription());
        // 回调不带租户：先按运单号定位包裹（不加锁），再按节点的锁顺序进入后续处理
        Shipment located = shipmentRepository.findByCarrierTracking(command.carrierCode().trim(),
                        command.trackingNo().trim())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("carrierCode", command.carrierCode(),
                                "trackingNo", command.trackingNo())));
        LogisticsTrack track = LogisticsTrack.create(IdWorker.getId(), located.getTenantId(),
                located.getShopId(), located.getId(), located.getCarrierCode(), located.getTrackingNo(),
                command.providerEventId(), trackStatus.code(), command.trackDescription().trim(),
                command.location(), occurredAtOrDefault(command.occurredAt()),
                LogisticsTrackSource.CALLBACK, command.rawPayload());
        if (trackStatus == LogisticsTrackStatus.SIGNED) {
            // 签收节点交给签收服务：内部按「履约单 → 包裹」加锁，避免与确认发货反序加锁死锁
            shipmentReceiveAppService.receiveFromCallback(located.getTenantId(), located.getShopId(),
                    located.getId());
            persistIfAbsent(track);
            log.info("[FULFILL][LOGISTICS] 回调签收处理完成 shipmentNo={}", located.getShipmentNo());
            return;
        }
        // 其它节点：按主键锁定包裹后落库并推进状态
        Shipment shipment = shipmentRepository.findByIdForUpdate(located.getTenantId(),
                        located.getShopId(), located.getId())
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("shipmentNo", located.getShipmentNo())));
        boolean created = persistIfAbsent(track);
        advanceShipmentStatus(shipment, trackStatus);
        log.info("[FULFILL][LOGISTICS] 回调轨迹处理完成 shipmentNo={} trackStatus={} created={}",
                shipment.getShipmentNo(), trackStatus.code(), created);
    }

    /**
     * 查询包裹轨迹（最新在前）。
     */
    public List<LogisticsTrack> list(long tenantId, long shopId, String fulfillmentNo, String shipmentNo) {
        FulfillmentOrder order = requireOrder(tenantId, shopId, fulfillmentNo);
        Shipment shipment = shipmentRepository.findByShipmentNo(tenantId, shopId, shipmentNo)
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("shipmentNo", shipmentNo)));
        requireBelongs(shipment, order, fulfillmentNo);
        return logisticsTrackRepository.findByShipmentId(tenantId, shopId, shipment.getId());
    }

    // ------------------------------------------------------------------
    // 落库与状态推进
    // ------------------------------------------------------------------

    /**
     * 幂等落库：已存在同事件则跳过。
     *
     * @return true 表示本次新增
     */
    private boolean persistIfAbsent(LogisticsTrack track) {
        if (logisticsTrackRepository.findByProviderEvent(track.getTenantId(), track.getCarrierCode(),
                track.getProviderEventId()).isPresent()) {
            return false;
        }
        try {
            logisticsTrackRepository.save(track);
            return true;
        } catch (DuplicateKeyException e) {
            // 并发重复回调：唯一键兜底，视为已处理
            log.info("[FULFILL][LOGISTICS] 轨迹事件重复，跳过 providerEventId={}", track.getProviderEventId());
            return false;
        }
    }

    /**
     * 包裹状态单向推进：仅 30/40/50/70 可推进到更大的状态；签收节点由签收服务处理。
     */
    private void advanceShipmentStatus(Shipment shipment, LogisticsTrackStatus trackStatus) {
        ShipmentStatus current = shipment.getStatus();
        if (current != ShipmentStatus.SHIPPED && current != ShipmentStatus.IN_TRANSIT
                && current != ShipmentStatus.DELIVERING && current != ShipmentStatus.EXCEPTION) {
            return;
        }
        ShipmentStatus target = trackStatus.targetStatus();
        if (target == ShipmentStatus.RECEIVED || target.code() <= current.code()) {
            return;
        }
        shipment.setStatus(target);
        shipmentRepository.update(shipment);
        log.info("[FULFILL][LOGISTICS] 包裹状态推进 shipmentNo={} {} -> {}",
                shipment.getShipmentNo(), current.code(), target.code());
    }

    // ------------------------------------------------------------------
    // 查询与校验
    // ------------------------------------------------------------------

    /**
     * 锁定包裹（轨迹写入串行化），并校验属于指定履约单、处于可记录轨迹状态。
     */
    private Shipment requireShipmentForUpdate(long tenantId, long shopId, String fulfillmentNo,
                                              String shipmentNo) {
        FulfillmentOrder order = requireOrder(tenantId, shopId, fulfillmentNo);
        Shipment shipment = shipmentRepository.findByShipmentNoForUpdate(tenantId, shopId, shipmentNo)
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                        Map.of("shipmentNo", shipmentNo)));
        requireBelongs(shipment, order, fulfillmentNo);
        requireTrackable(shipment);
        return shipment;
    }

    private FulfillmentOrder requireOrder(long tenantId, long shopId, String fulfillmentNo) {
        return fulfillmentOrderRepository.findByFulfillmentNo(tenantId, shopId, fulfillmentNo)
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_NOT_FOUND,
                        Map.of("fulfillmentNo", fulfillmentNo)));
    }

    private void requireBelongs(Shipment shipment, FulfillmentOrder order, String fulfillmentNo) {
        if (!order.getId().equals(shipment.getFulfillmentOrderId())) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_NOT_FOUND,
                    Map.of("shipmentNo", shipment.getShipmentNo(), "fulfillmentNo", fulfillmentNo));
        }
    }

    private void requireTrackable(Shipment shipment) {
        ShipmentStatus status = shipment.getStatus();
        if (status != ShipmentStatus.SHIPPED && status != ShipmentStatus.IN_TRANSIT
                && status != ShipmentStatus.DELIVERING && status != ShipmentStatus.EXCEPTION) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_STATUS_INVALID,
                    Map.of("shipmentNo", shipment.getShipmentNo(),
                            "status", String.valueOf(status == null ? null : status.code())));
        }
    }

    private List<LogisticsProviderEvent> queryProvider(Shipment shipment) {
        try {
            return logisticsProviderGateway.query(new LogisticsProviderQuery(shipment.getCarrierCode(),
                    shipment.getTrackingNo(), shipment.getShippedAt()));
        } catch (FulfillBusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PROVIDER_UNAVAILABLE,
                    Map.of("carrierCode", String.valueOf(shipment.getCarrierCode()),
                            "trackingNo", String.valueOf(shipment.getTrackingNo())));
        }
    }

    private void requireDescription(String description) {
        if (isBlank(description)) {
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PAYLOAD_INVALID,
                    Map.of("field", "trackDescription"));
        }
    }

    private LocalDateTime occurredAtOrDefault(LocalDateTime occurredAt) {
        return occurredAt == null ? LocalDateTime.now() : occurredAt;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
