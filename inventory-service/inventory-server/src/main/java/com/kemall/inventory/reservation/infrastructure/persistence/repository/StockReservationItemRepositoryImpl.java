package com.kemall.inventory.reservation.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.inventory.reservation.domain.model.StockReservationItem;
import com.kemall.inventory.reservation.domain.repository.ReservationItemRepository;
import com.kemall.inventory.reservation.infrastructure.persistence.entity.StockReservationItemPO;
import com.kemall.inventory.reservation.infrastructure.persistence.mapper.StockReservationItemMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 预占明细仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class StockReservationItemRepositoryImpl implements ReservationItemRepository {

    /** 单批插入上限，防超大 SQL */
    private static final int INSERT_BATCH_SIZE = 100;

    private final StockReservationItemMapper itemMapper;

    @Override
    public List<StockReservationItem> findByReservationId(long tenantId, long reservationId) {
        return itemMapper.selectByReservationId(tenantId, reservationId)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public void insertAll(List<StockReservationItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        List<StockReservationItemPO> pos = items.stream().map(this::toPO).peek(po -> {
            if (po.getId() == null) {
                po.setId(IdWorker.getId());
            }
        }).toList();
        // 分批插入，单批不超过 100 条
        for (int start = 0; start < pos.size(); start += INSERT_BATCH_SIZE) {
            itemMapper.batchInsert(pos.subList(start, Math.min(start + INSERT_BATCH_SIZE, pos.size())));
        }
    }

    private StockReservationItemPO toPO(StockReservationItem item) {
        StockReservationItemPO po = new StockReservationItemPO();
        po.setId(item.getId());
        po.setTenantId(item.getTenantId());
        po.setReservationId(item.getReservationId());
        po.setOrderLineNo(item.getOrderLineNo());
        po.setStockId(item.getStockId());
        po.setSkuId(item.getSkuId());
        po.setWarehouseId(item.getWarehouseId());
        po.setShopId(item.getShopId());
        po.setQuantity(item.getQuantity());
        return po;
    }

    private StockReservationItem toDomain(StockReservationItemPO po) {
        return StockReservationItem.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .reservationId(po.getReservationId())
                .orderLineNo(po.getOrderLineNo())
                .stockId(po.getStockId())
                .skuId(po.getSkuId())
                .warehouseId(po.getWarehouseId())
                .shopId(po.getShopId())
                .quantity(po.getQuantity())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
