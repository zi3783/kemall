package com.kemall.trade.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 售后数量预留明细行（按订单商品明细定位，SKU 冗余校验）。
 */
@Data
public class AfterSaleLockLineRpc implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long orderItemId;

    private Long skuId;

    /** 申请售后数量（> 0） */
    private Long quantity;
}
