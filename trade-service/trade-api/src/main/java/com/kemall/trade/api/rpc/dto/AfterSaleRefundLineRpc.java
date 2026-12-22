package com.kemall.trade.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 退款单创建请求明细行（SKU + 数量）。
 */
@Data
public class AfterSaleRefundLineRpc implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long skuId;

    private Long quantity;
}
