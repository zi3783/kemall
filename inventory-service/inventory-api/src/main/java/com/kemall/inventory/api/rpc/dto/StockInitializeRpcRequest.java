package com.kemall.inventory.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 库存初始化请求（RPC 契约）。
 */
@Data
public class StockInitializeRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long skuId;

    private Long warehouseId;

    /** 初始实物在库数量，>=0 */
    private Long onHandQty;

    /** 安全库存，>=0，缺省 0 */
    private Long safetyQty;
}
