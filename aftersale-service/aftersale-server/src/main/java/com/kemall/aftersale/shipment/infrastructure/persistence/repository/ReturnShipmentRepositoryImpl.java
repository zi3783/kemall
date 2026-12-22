package com.kemall.aftersale.shipment.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.aftersale.shipment.domain.model.ReturnShipment;
import com.kemall.aftersale.shipment.domain.model.ReturnShipmentItem;
import com.kemall.aftersale.shipment.domain.model.ReturnShipmentStatus;
import com.kemall.aftersale.shipment.domain.repository.ReturnShipmentRepository;
import com.kemall.aftersale.shipment.infrastructure.persistence.entity.ReturnShipmentItemPO;
import com.kemall.aftersale.shipment.infrastructure.persistence.entity.ReturnShipmentPO;
import com.kemall.aftersale.shipment.infrastructure.persistence.mapper.ReturnShipmentItemMapper;
import com.kemall.aftersale.shipment.infrastructure.persistence.mapper.ReturnShipmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 退货包裹聚合仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class ReturnShipmentRepositoryImpl implements ReturnShipmentRepository {

    private final ReturnShipmentMapper shipmentMapper;

    private final ReturnShipmentItemMapper shipmentItemMapper;

    @Override
    public void save(ReturnShipment shipment) {
        shipmentMapper.insert(toPO(shipment));
        List<ReturnShipmentItem> items = shipment.getItems().stream()
                .sorted(Comparator.comparing(ReturnShipmentItem::getAftersaleItemId))
                .toList();
        for (ReturnShipmentItem item : items) {
            shipmentItemMapper.insert(toItemPO(item, shipment));
        }
    }

    @Override
    public void update(ReturnShipment shipment) {
        shipmentMapper.updateById(toPO(shipment));
    }

    @Override
    public Optional<ReturnShipment> findById(long tenantId, long shopId, long id) {
        ReturnShipmentPO po = shipmentMapper.selectOne(new LambdaQueryWrapper<ReturnShipmentPO>()
                .eq(ReturnShipmentPO::getTenantId, tenantId)
                .eq(ReturnShipmentPO::getShopId, shopId)
                .eq(ReturnShipmentPO::getId, id));
        return Optional.ofNullable(po).map(this::loadWithItems);
    }

    @Override
    public Optional<ReturnShipment> findByIdForUpdate(long tenantId, long shopId, long id) {
        ReturnShipmentPO po = shipmentMapper.findByIdForUpdate(tenantId, shopId, id);
        if (po == null) {
            return Optional.empty();
        }
        List<ReturnShipmentItemPO> itemPOs =
                shipmentItemMapper.lockByShipmentId(tenantId, shopId, po.getAftersaleId(), id);
        return Optional.of(toDomain(po, itemPOs));
    }

    @Override
    public Optional<ReturnShipment> findByReturnNo(long tenantId, String returnNo) {
        ReturnShipmentPO po = shipmentMapper.selectOne(new LambdaQueryWrapper<ReturnShipmentPO>()
                .eq(ReturnShipmentPO::getTenantId, tenantId)
                .eq(ReturnShipmentPO::getReturnNo, returnNo));
        return Optional.ofNullable(po).map(this::loadWithItems);
    }

    @Override
    public Optional<ReturnShipment> findByCarrierTracking(String carrierCode, String trackingNo) {
        ReturnShipmentPO po = shipmentMapper.selectOne(new LambdaQueryWrapper<ReturnShipmentPO>()
                .eq(ReturnShipmentPO::getCarrierCode, carrierCode)
                .eq(ReturnShipmentPO::getTrackingNo, trackingNo)
                .orderByAsc(ReturnShipmentPO::getId)
                .last("LIMIT 1"));
        return Optional.ofNullable(po).map(this::loadWithItems);
    }

    @Override
    public boolean existsActiveByCarrierTracking(long tenantId, String carrierCode, String trackingNo) {
        return shipmentMapper.selectCount(new LambdaQueryWrapper<ReturnShipmentPO>()
                .eq(ReturnShipmentPO::getTenantId, tenantId)
                .eq(ReturnShipmentPO::getCarrierCode, carrierCode)
                .eq(ReturnShipmentPO::getTrackingNo, trackingNo)
                .ne(ReturnShipmentPO::getStatus, ReturnShipmentStatus.CANCELLED.code())) > 0;
    }

    @Override
    public List<ReturnShipment> findByAftersale(long tenantId, long shopId, long aftersaleId) {
        return shipmentMapper.selectList(new LambdaQueryWrapper<ReturnShipmentPO>()
                        .eq(ReturnShipmentPO::getTenantId, tenantId)
                        .eq(ReturnShipmentPO::getShopId, shopId)
                        .eq(ReturnShipmentPO::getAftersaleId, aftersaleId)
                        .orderByAsc(ReturnShipmentPO::getCreatedAt))
                .stream().map(this::loadWithItems).toList();
    }

    @Override
    public Map<Long, Long> sumReturnedQtyByAftersale(long tenantId, long shopId, long aftersaleId) {
        return shipmentItemMapper.sumReturnedQtyByAftersale(tenantId, shopId, aftersaleId).stream()
                .collect(Collectors.toMap(
                        row -> ((Number) row.get("item_id")).longValue(),
                        row -> ((Number) row.get("total_qty")).longValue()));
    }

    private ReturnShipment loadWithItems(ReturnShipmentPO po) {
        List<ReturnShipmentItemPO> itemPOs = shipmentItemMapper.selectList(
                new LambdaQueryWrapper<ReturnShipmentItemPO>()
                        .eq(ReturnShipmentItemPO::getTenantId, po.getTenantId())
                        .eq(ReturnShipmentItemPO::getShopId, po.getShopId())
                        .eq(ReturnShipmentItemPO::getAftersaleId, po.getAftersaleId())
                        .eq(ReturnShipmentItemPO::getReturnShipmentId, po.getId())
                        .orderByAsc(ReturnShipmentItemPO::getAftersaleItemId));
        return toDomain(po, itemPOs);
    }

    private ReturnShipment toDomain(ReturnShipmentPO po, List<ReturnShipmentItemPO> itemPOs) {
        ReturnShipment shipment = ReturnShipment.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .returnNo(po.getReturnNo())
                .carrierCode(po.getCarrierCode())
                .carrierName(po.getCarrierName())
                .trackingNo(po.getTrackingNo())
                .senderName(po.getSenderName())
                .senderPhone(po.getSenderPhone())
                .receiverName(po.getReceiverName())
                .receiverPhone(po.getReceiverPhone())
                .receiverAddress(po.getReceiverAddress())
                .status(ReturnShipmentStatus.fromCode(po.getStatus()))
                .shippedAt(po.getShippedAt())
                .receivedAt(po.getReceivedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .items(new java.util.ArrayList<>())
                .build();
        itemPOs.stream().map(p -> ReturnShipmentItem.builder()
                        .id(p.getId())
                        .tenantId(p.getTenantId())
                        .shopId(p.getShopId())
                        .aftersaleId(p.getAftersaleId())
                        .returnShipmentId(p.getReturnShipmentId())
                        .aftersaleItemId(p.getAftersaleItemId())
                        .returnQty(p.getReturnQty())
                        .createdAt(p.getCreatedAt())
                        .build())
                .forEach(shipment.getItems()::add);
        return shipment;
    }

    private ReturnShipmentPO toPO(ReturnShipment shipment) {
        ReturnShipmentPO po = new ReturnShipmentPO();
        po.setId(shipment.getId() == null ? IdWorker.getId() : shipment.getId());
        po.setTenantId(shipment.getTenantId());
        po.setShopId(shipment.getShopId());
        po.setAftersaleId(shipment.getAftersaleId());
        po.setReturnNo(shipment.getReturnNo());
        po.setCarrierCode(shipment.getCarrierCode());
        po.setCarrierName(shipment.getCarrierName());
        po.setTrackingNo(shipment.getTrackingNo());
        po.setSenderName(shipment.getSenderName());
        po.setSenderPhone(shipment.getSenderPhone());
        po.setReceiverName(shipment.getReceiverName());
        po.setReceiverPhone(shipment.getReceiverPhone());
        po.setReceiverAddress(shipment.getReceiverAddress());
        po.setStatus(shipment.getStatus() == null ? null : shipment.getStatus().code());
        po.setShippedAt(shipment.getShippedAt());
        po.setReceivedAt(shipment.getReceivedAt());
        return po;
    }

    private ReturnShipmentItemPO toItemPO(ReturnShipmentItem item, ReturnShipment shipment) {
        ReturnShipmentItemPO po = new ReturnShipmentItemPO();
        po.setId(item.getId() == null ? IdWorker.getId() : item.getId());
        po.setTenantId(shipment.getTenantId());
        po.setShopId(shipment.getShopId());
        po.setAftersaleId(shipment.getAftersaleId());
        po.setReturnShipmentId(shipment.getId());
        po.setAftersaleItemId(item.getAftersaleItemId());
        po.setReturnQty(item.getReturnQty());
        po.setCreatedAt(LocalDateTime.now());
        return po;
    }
}
