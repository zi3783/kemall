package com.kemall.inventory.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 库存预占请求（RPC 契约，all-or-nothing）。
 */
@Data
public class ReserveStockRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String orderNo;

    private List<ReserveOrderLineRpc> lines;

    /** 过期时间，缺省为当前时间 + 30 分钟；必须晚于当前时间 */
    private LocalDateTime expireAt;
}
