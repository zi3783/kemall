package com.kemall.aftersale.inspection.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.aftersale.inspection.domain.model.AftersaleInspection;
import com.kemall.aftersale.inspection.domain.model.AftersaleInspectionItem;
import com.kemall.aftersale.inspection.domain.model.InspectionStatus;
import com.kemall.aftersale.inspection.domain.repository.InspectionRepository;
import com.kemall.aftersale.inspection.infrastructure.persistence.entity.AftersaleInspectionItemPO;
import com.kemall.aftersale.inspection.infrastructure.persistence.entity.AftersaleInspectionPO;
import com.kemall.aftersale.inspection.infrastructure.persistence.mapper.AftersaleInspectionItemMapper;
import com.kemall.aftersale.inspection.infrastructure.persistence.mapper.AftersaleInspectionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 验收记录仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class InspectionRepositoryImpl implements InspectionRepository {

    private final AftersaleInspectionMapper inspectionMapper;

    private final AftersaleInspectionItemMapper inspectionItemMapper;

    @Override
    public void save(AftersaleInspection inspection) {
        inspectionMapper.insert(toPO(inspection));
        for (AftersaleInspectionItem item : sortedItems(inspection)) {
            inspectionItemMapper.insert(toItemPO(item));
        }
    }

    @Override
    public void update(AftersaleInspection inspection) {
        inspectionMapper.updateById(toPO(inspection));
        for (AftersaleInspectionItem item : sortedItems(inspection)) {
            inspectionItemMapper.updateById(toItemPO(item));
        }
    }

    @Override
    public Optional<AftersaleInspection> findById(long tenantId, long shopId, long id) {
        AftersaleInspectionPO po = inspectionMapper.selectOne(new LambdaQueryWrapper<AftersaleInspectionPO>()
                .eq(AftersaleInspectionPO::getTenantId, tenantId)
                .eq(AftersaleInspectionPO::getShopId, shopId)
                .eq(AftersaleInspectionPO::getId, id));
        return Optional.ofNullable(po).map(this::loadWithItems);
    }

    @Override
    public Optional<AftersaleInspection> findByIdForUpdate(long tenantId, long shopId, long id) {
        AftersaleInspectionPO po = inspectionMapper.findByIdForUpdate(tenantId, shopId, id);
        if (po == null) {
            return Optional.empty();
        }
        List<AftersaleInspectionItemPO> itemPOs =
                inspectionItemMapper.lockByInspectionId(tenantId, shopId, po.getAftersaleId(), id);
        return Optional.of(toDomain(po, itemPOs));
    }

    @Override
    public List<AftersaleInspection> findByShipment(long tenantId, long shopId, long returnShipmentId) {
        return inspectionMapper.selectList(new LambdaQueryWrapper<AftersaleInspectionPO>()
                        .eq(AftersaleInspectionPO::getTenantId, tenantId)
                        .eq(AftersaleInspectionPO::getShopId, shopId)
                        .eq(AftersaleInspectionPO::getReturnShipmentId, returnShipmentId)
                        .orderByAsc(AftersaleInspectionPO::getInspectionRound))
                .stream().map(this::loadWithItems).toList();
    }

    @Override
    public int maxInspectionRound(long tenantId, long shopId, long returnShipmentId) {
        return inspectionMapper.maxInspectionRound(tenantId, shopId, returnShipmentId);
    }

    @Override
    public List<AftersaleInspectionItem> findItemsByAftersale(long tenantId, long shopId, long aftersaleId) {
        return inspectionItemMapper.selectList(new LambdaQueryWrapper<AftersaleInspectionItemPO>()
                        .eq(AftersaleInspectionItemPO::getTenantId, tenantId)
                        .eq(AftersaleInspectionItemPO::getShopId, shopId)
                        .eq(AftersaleInspectionItemPO::getAftersaleId, aftersaleId)
                        .orderByAsc(AftersaleInspectionItemPO::getAftersaleItemId))
                .stream().map(this::toItemDomain).toList();
    }

    private List<AftersaleInspectionItem> sortedItems(AftersaleInspection inspection) {
        return inspection.getItems().stream()
                .sorted(Comparator.comparing(AftersaleInspectionItem::getAftersaleItemId))
                .toList();
    }

    private AftersaleInspection loadWithItems(AftersaleInspectionPO po) {
        List<AftersaleInspectionItemPO> itemPOs = inspectionItemMapper.selectList(
                new LambdaQueryWrapper<AftersaleInspectionItemPO>()
                        .eq(AftersaleInspectionItemPO::getTenantId, po.getTenantId())
                        .eq(AftersaleInspectionItemPO::getShopId, po.getShopId())
                        .eq(AftersaleInspectionItemPO::getAftersaleId, po.getAftersaleId())
                        .eq(AftersaleInspectionItemPO::getInspectionId, po.getId())
                        .orderByAsc(AftersaleInspectionItemPO::getAftersaleItemId));
        return toDomain(po, itemPOs);
    }

    private AftersaleInspection toDomain(AftersaleInspectionPO po, List<AftersaleInspectionItemPO> itemPOs) {
        AftersaleInspection inspection = AftersaleInspection.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .returnShipmentId(po.getReturnShipmentId())
                .inspectionRound(po.getInspectionRound())
                .status(InspectionStatus.fromCode(po.getStatus()))
                .inspectorId(po.getInspectorId())
                .inspectorType(po.getInspectorType())
                .remark(po.getRemark())
                .inspectedAt(po.getInspectedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .items(new java.util.ArrayList<>())
                .build();
        itemPOs.stream().map(this::toItemDomain).forEach(inspection.getItems()::add);
        return inspection;
    }

    private AftersaleInspectionItem toItemDomain(AftersaleInspectionItemPO po) {
        return AftersaleInspectionItem.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .inspectionId(po.getInspectionId())
                .aftersaleItemId(po.getAftersaleItemId())
                .receivedQty(po.getReceivedQty())
                .acceptedQty(po.getAcceptedQty())
                .rejectedQty(po.getRejectedQty())
                .rejectReasonCode(po.getRejectReasonCode())
                .rejectReason(po.getRejectReason())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private AftersaleInspectionPO toPO(AftersaleInspection inspection) {
        AftersaleInspectionPO po = new AftersaleInspectionPO();
        po.setId(inspection.getId() == null ? IdWorker.getId() : inspection.getId());
        po.setTenantId(inspection.getTenantId());
        po.setShopId(inspection.getShopId());
        po.setAftersaleId(inspection.getAftersaleId());
        po.setReturnShipmentId(inspection.getReturnShipmentId());
        po.setInspectionRound(inspection.getInspectionRound());
        po.setStatus(inspection.getStatus() == null ? null : inspection.getStatus().code());
        po.setInspectorId(inspection.getInspectorId());
        po.setInspectorType(inspection.getInspectorType());
        po.setRemark(inspection.getRemark());
        po.setInspectedAt(inspection.getInspectedAt());
        return po;
    }

    private AftersaleInspectionItemPO toItemPO(AftersaleInspectionItem item) {
        AftersaleInspectionItemPO po = new AftersaleInspectionItemPO();
        po.setId(item.getId() == null ? IdWorker.getId() : item.getId());
        po.setTenantId(item.getTenantId());
        po.setShopId(item.getShopId());
        po.setAftersaleId(item.getAftersaleId());
        po.setInspectionId(item.getInspectionId());
        po.setAftersaleItemId(item.getAftersaleItemId());
        po.setReceivedQty(item.getReceivedQty());
        po.setAcceptedQty(item.getAcceptedQty());
        po.setRejectedQty(item.getRejectedQty());
        po.setRejectReasonCode(item.getRejectReasonCode());
        po.setRejectReason(item.getRejectReason());
        return po;
    }
}
