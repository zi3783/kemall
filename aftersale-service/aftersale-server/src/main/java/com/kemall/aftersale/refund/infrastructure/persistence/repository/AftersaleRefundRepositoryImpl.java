package com.kemall.aftersale.refund.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.aftersale.refund.domain.model.AftersaleRefundItem;
import com.kemall.aftersale.refund.domain.model.AftersaleRefundRecord;
import com.kemall.aftersale.refund.domain.model.RefundRecordStatus;
import com.kemall.aftersale.refund.domain.repository.AftersaleRefundRepository;
import com.kemall.aftersale.refund.infrastructure.persistence.entity.AftersaleRefundItemPO;
import com.kemall.aftersale.refund.infrastructure.persistence.entity.AftersaleRefundRecordPO;
import com.kemall.aftersale.refund.infrastructure.persistence.mapper.AftersaleRefundItemMapper;
import com.kemall.aftersale.refund.infrastructure.persistence.mapper.AftersaleRefundRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 售后退款关联仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class AftersaleRefundRepositoryImpl implements AftersaleRefundRepository {

    private final AftersaleRefundRecordMapper recordMapper;

    private final AftersaleRefundItemMapper itemMapper;

    @Override
    public void save(AftersaleRefundRecord record) {
        recordMapper.insert(toRecordPO(record));
        List<AftersaleRefundItem> items = record.getItems().stream()
                .sorted(Comparator.comparing(AftersaleRefundItem::getAftersaleItemId))
                .toList();
        for (AftersaleRefundItem item : items) {
            itemMapper.insert(toItemPO(item, record));
        }
    }

    @Override
    public void update(AftersaleRefundRecord record) {
        recordMapper.updateById(toRecordPO(record));
    }

    @Override
    public Optional<AftersaleRefundRecord> findById(long tenantId, long shopId, long id) {
        AftersaleRefundRecordPO po = recordMapper.selectOne(new LambdaQueryWrapper<AftersaleRefundRecordPO>()
                .eq(AftersaleRefundRecordPO::getTenantId, tenantId)
                .eq(AftersaleRefundRecordPO::getShopId, shopId)
                .eq(AftersaleRefundRecordPO::getId, id));
        return Optional.ofNullable(po).map(this::loadWithItems);
    }

    @Override
    public Optional<AftersaleRefundRecord> findByRefundNo(long tenantId, String refundNo) {
        AftersaleRefundRecordPO po = recordMapper.selectOne(new LambdaQueryWrapper<AftersaleRefundRecordPO>()
                .eq(AftersaleRefundRecordPO::getTenantId, tenantId)
                .eq(AftersaleRefundRecordPO::getRefundNo, refundNo));
        return Optional.ofNullable(po).map(this::loadWithItems);
    }

    @Override
    public List<AftersaleRefundRecord> findByAftersale(long tenantId, long shopId, long aftersaleId) {
        return recordMapper.selectList(new LambdaQueryWrapper<AftersaleRefundRecordPO>()
                        .eq(AftersaleRefundRecordPO::getTenantId, tenantId)
                        .eq(AftersaleRefundRecordPO::getShopId, shopId)
                        .eq(AftersaleRefundRecordPO::getAftersaleId, aftersaleId)
                        .orderByAsc(AftersaleRefundRecordPO::getCreatedAt))
                .stream().map(this::loadWithItems).toList();
    }

    private AftersaleRefundRecord loadWithItems(AftersaleRefundRecordPO po) {
        List<AftersaleRefundItemPO> itemPOs = itemMapper.selectList(
                new LambdaQueryWrapper<AftersaleRefundItemPO>()
                        .eq(AftersaleRefundItemPO::getTenantId, po.getTenantId())
                        .eq(AftersaleRefundItemPO::getShopId, po.getShopId())
                        .eq(AftersaleRefundItemPO::getAftersaleId, po.getAftersaleId())
                        .eq(AftersaleRefundItemPO::getAftersaleRefundRecordId, po.getId())
                        .orderByAsc(AftersaleRefundItemPO::getAftersaleItemId));
        AftersaleRefundRecord record = toDomain(po);
        itemPOs.stream().map(this::toItemDomain).forEach(record.getItems()::add);
        return record;
    }

    private AftersaleRefundRecord toDomain(AftersaleRefundRecordPO po) {
        return AftersaleRefundRecord.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .tradeRefundOrderId(po.getTradeRefundOrderId())
                .refundNo(po.getRefundNo())
                .refundAmount(po.getRefundAmount())
                .currency(po.getCurrency())
                .status(RefundRecordStatus.fromCode(po.getStatus()))
                .failureReason(po.getFailureReason())
                .completedAt(po.getCompletedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .items(new java.util.ArrayList<>())
                .build();
    }

    private AftersaleRefundItem toItemDomain(AftersaleRefundItemPO po) {
        return AftersaleRefundItem.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aftersaleId(po.getAftersaleId())
                .aftersaleRefundRecordId(po.getAftersaleRefundRecordId())
                .aftersaleItemId(po.getAftersaleItemId())
                .tradeRefundOrderItemId(po.getTradeRefundOrderItemId())
                .refundQty(po.getRefundQty())
                .refundAmount(po.getRefundAmount())
                .createdAt(po.getCreatedAt())
                .build();
    }

    private AftersaleRefundRecordPO toRecordPO(AftersaleRefundRecord record) {
        AftersaleRefundRecordPO po = new AftersaleRefundRecordPO();
        po.setId(record.getId() == null ? IdWorker.getId() : record.getId());
        po.setTenantId(record.getTenantId());
        po.setShopId(record.getShopId());
        po.setAftersaleId(record.getAftersaleId());
        po.setTradeRefundOrderId(record.getTradeRefundOrderId());
        po.setRefundNo(record.getRefundNo());
        po.setRefundAmount(record.getRefundAmount());
        po.setCurrency(record.getCurrency());
        po.setStatus(record.getStatus() == null ? null : record.getStatus().code());
        po.setFailureReason(record.getFailureReason());
        po.setCompletedAt(record.getCompletedAt());
        return po;
    }

    private AftersaleRefundItemPO toItemPO(AftersaleRefundItem item, AftersaleRefundRecord record) {
        AftersaleRefundItemPO po = new AftersaleRefundItemPO();
        po.setId(item.getId() == null ? IdWorker.getId() : item.getId());
        po.setTenantId(record.getTenantId());
        po.setShopId(record.getShopId());
        po.setAftersaleId(record.getAftersaleId());
        po.setAftersaleRefundRecordId(record.getId());
        po.setAftersaleItemId(item.getAftersaleItemId());
        po.setTradeRefundOrderItemId(item.getTradeRefundOrderItemId());
        po.setRefundQty(item.getRefundQty());
        po.setRefundAmount(item.getRefundAmount());
        po.setCreatedAt(LocalDateTime.now());
        return po;
    }
}
