package com.kemall.inventory.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 售后退货入库明细（RPC 契约）。
 *
 * <p>售后侧逐明细调用（幂等粒度 = 售后明细），仓库由 Provider 定位，
 * 调用方无需指定。</p>
 */
@Data
public class StockAftersaleInboundLineRpc implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long skuId;

    /** 入库数量，>0（验收通过数量） */
    private Long quantity;
}
