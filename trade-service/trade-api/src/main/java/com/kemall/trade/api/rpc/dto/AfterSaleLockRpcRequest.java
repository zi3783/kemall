package com.kemall.trade.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 售后数量预留请求（幂等按 aftersaleNo 裁决，异参拒绝）。
 */
@Data
public class AfterSaleLockRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private String orderNo;

    /** 售后单号（aftersale_order.aftersale_no，预留业务身份） */
    private String aftersaleNo;

    /** 预留明细（同一售后单内明细不允许重复） */
    private List<AfterSaleLockLineRpc> lines;
}
