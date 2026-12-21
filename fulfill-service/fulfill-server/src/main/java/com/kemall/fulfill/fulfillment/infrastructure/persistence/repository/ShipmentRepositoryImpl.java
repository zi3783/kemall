package com.kemall.fulfill.fulfillment.infrastructure.persistence.repository;

import com.kemall.fulfill.fulfillment.domain.model.Shipment;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentItem;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentStatus;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.fulfillment.domain.repository.ShipmentRepository;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.ShipmentItemPO;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.ShipmentPO;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper.ShipmentItemMapper;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper.ShipmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 包裹聚合仓储实现。
 *
 * <p>聚合装配：包裹主记录 + 发货明细（IN 批查）；明细插入按 fulfillmentOrderItemId 升序
 * （多记录写库稳定排序，防死锁约定）。</p>
 */
@Repository
@RequiredArgsConstructor
public class ShipmentRepositoryImpl implements ShipmentRepository {

    private final ShipmentMapper shipmentMapper;

    private final ShipmentItemMapper shipmentItemMapper;

    @Override
    public void save(Shipment shipment) {
        shipmentMapper.insert(toPO(shipment));
        List<ShipmentItem> items = shipment.getItems() == null ? List.of() : shipment.getItems();
        items.stream()
                .sorted(Comparator.comparing(ShipmentItem::getFulfillmentOrderItemId))
                .forEach(item -> shipmentItemMapper.insert(toPO(item)));
    }

    @Override
    public Optional<Shipment> findById(long tenantId, long shopId, long shipmentId) {
        return Optional.ofNullable(shipmentMapper.selectByIdAndShop(tenantId, shopId, shipmentId))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public List<Shipment> findByFulfillmentOrderId(long tenantId, long shopId, long fulfillmentOrderId) {
        return assemble(tenantId,
                shipmentMapper.selectByFulfillmentOrderId(tenantId, shopId, fulfillmentOrderId));
    }

    @Override
    public boolean existsPending(long tenantId, long shopId, long fulfillmentOrderId) {
        return shipmentMapper.countPending(tenantId, shopId, fulfillmentOrderId) > 0;
    }

    @Override
    public Map<Long, Long> reservedQuantities(long tenantId, long shopId, long fulfillmentOrderId) {
        return shipmentItemMapper.selectPendingByFulfillmentOrderId(tenantId, shopId, fulfillmentOrderId)
                .stream()
                .collect(Collectors.groupingBy(ShipmentItemPO::getFulfillmentOrderItemId,
                        Collectors.summingLong(item -> item.getQuantity() == null ? 0L : item.getQuantity())));
    }

    @Override
    public boolean existsByCarrierTracking(long tenantId, String carrierCode, String trackingNo) {
        if (carrierCode == null || trackingNo == null) {
            return false;
        }
        return shipmentMapper.countByCarrierTracking(tenantId, carrierCode, trackingNo) > 0;
    }

    @Override
    public Optional<Shipment> findByShipmentNo(long tenantId, long shopId, String shipmentNo) {
        return Optional.ofNullable(shipmentMapper.selectByShipmentNo(tenantId, shopId, shipmentNo))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<Shipment> findByShipmentNoForUpdate(long tenantId, long shopId, String shipmentNo) {
        return Optional.ofNullable(shipmentMapper.selectByShipmentNoForUpdate(tenantId, shopId, shipmentNo))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<Shipment> findByIdForUpdate(long tenantId, long shopId, long shipmentId) {
        return Optional.ofNullable(shipmentMapper.selectByIdForUpdate(tenantId, shopId, shipmentId))
                .map(po -> assemble(tenantId, List.of(po)).get(0));
    }

    @Override
    public Optional<Shipment> findByCarrierTracking(String carrierCode, String trackingNo) {
        if (carrierCode == null || trackingNo == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(shipmentMapper.selectByCarrierTracking(carrierCode, trackingNo))
                .map(po -> assemble(po.getTenantId(), List.of(po)).get(0));
    }

    @Override
    public void update(Shipment shipment) {
        // @Version 乐观锁：updateById 自动追加 version 条件并递增
        int rows = shipmentMapper.updateById(toPO(shipment));
        if (rows == 0) {
            throw new FulfillBusinessException(FulfillErrorCode.SHIPMENT_CONCURRENT_MODIFIED,
                    Map.of("shipmentNo", String.valueOf(shipment.getShipmentNo())));
        }
    }

    private List<Shipment> assemble(long tenantId, List<ShipmentPO> pos) {
        if (pos == null || pos.isEmpty()) {
            return List.of();
        }
        List<Long> ids = pos.stream().map(ShipmentPO::getId).toList();
        Map<Long, List<ShipmentItemPO>> itemsById = shipmentItemMapper.selectByShipmentIds(tenantId, ids)
                .stream().collect(Collectors.groupingBy(ShipmentItemPO::getShipmentId));
        List<Shipment> shipments = new ArrayList<>(pos.size());
        for (ShipmentPO po : pos) {
            Shipment shipment = toDomain(po);
            shipment.setItems(itemsById.getOrDefault(po.getId(), List.of())
                    .stream().map(this::toDomain).collect(Collectors.toCollection(ArrayList::new)));
            shipments.add(shipment);
        }
        return shipments;
    }

    private ShipmentPO toPO(Shipment shipment) {
        ShipmentPO po = new ShipmentPO();
        po.setId(shipment.getId());
        po.setTenantId(shipment.getTenantId());
        po.setShopId(shipment.getShopId());
        po.setFulfillmentOrderId(shipment.getFulfillmentOrderId());
        po.setShipmentNo(shipment.getShipmentNo());
        po.setStatus(shipment.getStatus() == null ? null : shipment.getStatus().code());
        po.setCarrierCode(shipment.getCarrierCode());
        po.setCarrierName(shipment.getCarrierName());
        po.setTrackingNo(shipment.getTrackingNo());
        po.setSenderName(shipment.getSenderName());
        po.setSenderPhone(shipment.getSenderPhone());
        po.setSenderAddress(shipment.getSenderAddress());
        po.setReceiverName(shipment.getReceiverName());
        po.setReceiverPhone(shipment.getReceiverPhone());
        po.setReceiverCountry(shipment.getReceiverCountry());
        po.setReceiverState(shipment.getReceiverState());
        po.setReceiverCity(shipment.getReceiverCity());
        po.setReceiverDistrict(shipment.getReceiverDistrict());
        po.setReceiverAddress(shipment.getReceiverAddress());
        po.setReceiverPostalCode(shipment.getReceiverPostalCode());
        po.setShippedAt(shipment.getShippedAt());
        po.setSignedAt(shipment.getSignedAt());
        po.setSignedSource(shipment.getSignedSource());
        po.setSignedBy(shipment.getSignedBy());
        po.setCanceledAt(shipment.getCanceledAt());
        po.setRemark(shipment.getRemark());
        po.setVersion(shipment.getVersion());
        return po;
    }

    private Shipment toDomain(ShipmentPO po) {
        return Shipment.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .fulfillmentOrderId(po.getFulfillmentOrderId())
                .shipmentNo(po.getShipmentNo())
                .status(ShipmentStatus.fromCode(po.getStatus()))
                .carrierCode(po.getCarrierCode())
                .carrierName(po.getCarrierName())
                .trackingNo(po.getTrackingNo())
                .senderName(po.getSenderName())
                .senderPhone(po.getSenderPhone())
                .senderAddress(po.getSenderAddress())
                .receiverName(po.getReceiverName())
                .receiverPhone(po.getReceiverPhone())
                .receiverCountry(po.getReceiverCountry())
                .receiverState(po.getReceiverState())
                .receiverCity(po.getReceiverCity())
                .receiverDistrict(po.getReceiverDistrict())
                .receiverAddress(po.getReceiverAddress())
                .receiverPostalCode(po.getReceiverPostalCode())
                .shippedAt(po.getShippedAt())
                .signedAt(po.getSignedAt())
                .signedSource(po.getSignedSource())
                .signedBy(po.getSignedBy())
                .canceledAt(po.getCanceledAt())
                .remark(po.getRemark())
                .version(po.getVersion())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private ShipmentItemPO toPO(ShipmentItem item) {
        ShipmentItemPO po = new ShipmentItemPO();
        po.setId(item.getId());
        po.setTenantId(item.getTenantId());
        po.setShopId(item.getShopId());
        po.setFulfillmentOrderId(item.getFulfillmentOrderId());
        po.setShipmentId(item.getShipmentId());
        po.setFulfillmentOrderItemId(item.getFulfillmentOrderItemId());
        po.setOrderId(item.getOrderId());
        po.setOrderItemId(item.getOrderItemId());
        po.setSkuId(item.getSkuId());
        po.setSkuName(item.getSkuName());
        po.setSkuSpecJson(item.getSkuSpecJson());
        po.setQuantity(item.getQuantity());
        return po;
    }

    private ShipmentItem toDomain(ShipmentItemPO po) {
        return ShipmentItem.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .fulfillmentOrderId(po.getFulfillmentOrderId())
                .shipmentId(po.getShipmentId())
                .fulfillmentOrderItemId(po.getFulfillmentOrderItemId())
                .orderId(po.getOrderId())
                .orderItemId(po.getOrderItemId())
                .skuId(po.getSkuId())
                .skuName(po.getSkuName())
                .skuSpecJson(po.getSkuSpecJson())
                .quantity(po.getQuantity())
                .build();
    }
}
