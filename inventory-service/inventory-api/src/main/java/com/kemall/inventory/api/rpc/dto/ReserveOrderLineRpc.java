package com.kemall.inventory.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 预占订单行（RPC 契约）。
 */
@Data
public class ReserveOrderLineRpc implements Serializable {

    private static final long serialVersionUID = 1L;

    private String orderLineNo;

    private Long skuId;

    /** 预占数量，>0 */
    private Long quantity;
}
