package com.kemall.inventory.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 批量 SKU 库存查询请求（RPC 契约）。
 */
@Data
public class StockBatchQueryRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** SKU ID 集合，最多 100 个 */
    private List<Long> skuIds;
}
