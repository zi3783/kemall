package com.kemall.inventory.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 库存入库请求（RPC 契约）。
 */
@Data
public class StockInboundRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long skuId;

    private Long warehouseId;

    /** 入库数量，>0 */
    private Long quantity;
}
