package com.kemall.inventory.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 库存调整请求（增量，RPC 契约）。
 */
@Data
public class StockAdjustRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long skuId;

    private Long warehouseId;

    /** 调整增量，可正可负，不能为 0 */
    private Long delta;
}
