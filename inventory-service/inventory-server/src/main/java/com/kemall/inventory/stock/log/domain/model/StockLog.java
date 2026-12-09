package com.kemall.inventory.stock.log.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 库存变更流水实体（append-only）。
 *
 * <p>归属约定：{@code shopId} 为发起业务的店铺（>0），{@code stockShopId} 为实际库存归属
 * （0=租户共享，>0=店铺私有）。一条操作可能产生多条归属不同的流水。</p>
 *
 * <p>不变量：{@code afterOnHand = beforeOnHand + changeOnHand}，
 * {@code afterReserved = beforeReserved + changeReserved}（DB CHECK 兜底）。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockLog {

    private Long id;

    private Long tenantId;

    /** 发起业务的店铺（>0） */
    private Long shopId;

    /** 实际库存归属店铺（0=租户共享） */
    private Long stockShopId;

    private Long operationId;

    private String operationNo;

    private Long skuId;

    private Long warehouseId;

    private String bizType;

    private String bizNo;

    private String operationType;

    /** 实物库存变化量（正增负减） */
    private Long changeOnHand;

    /** 预占库存变化量（正增负减） */
    private Long changeReserved;

    private Long beforeOnHand;

    private Long afterOnHand;

    private Long beforeReserved;

    private Long afterReserved;

    private LocalDateTime createdAt;
}
