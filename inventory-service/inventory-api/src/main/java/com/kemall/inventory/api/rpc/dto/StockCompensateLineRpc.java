package com.kemall.inventory.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 补偿入库明细行（RPC 契约）。
 *
 * <p>仓库由 inventory 侧按订单预占明细快照定位，调用方只提供 SKU 与数量。</p>
 */
@Data
public class StockCompensateLineRpc implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long skuId;

    /** 补偿入库数量，&gt;0，且不得超过该 SKU 预占明细数量 */
    private Long quantity;
}
