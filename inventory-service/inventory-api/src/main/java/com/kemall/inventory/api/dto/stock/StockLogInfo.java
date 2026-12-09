package com.kemall.inventory.api.dto.stock;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 库存变更流水信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockLogInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long tenantId;

    /** 发起业务的店铺 */
    private Long shopId;

    /** 实际库存归属店铺，0=租户共享库存 */
    private Long stockShopId;

    private Long operationId;

    private String operationNo;

    private Long skuId;

    private Long warehouseId;

    private String bizType;

    private String bizNo;

    private String operationType;

    /** 实物库存变化量 */
    private Long changeOnHand;

    /** 预占库存变化量 */
    private Long changeReserved;

    private Long beforeOnHand;

    private Long afterOnHand;

    private Long beforeReserved;

    private Long afterReserved;

    private LocalDateTime createdAt;
}
