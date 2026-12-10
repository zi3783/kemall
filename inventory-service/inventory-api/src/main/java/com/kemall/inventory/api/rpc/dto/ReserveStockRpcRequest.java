package com.kemall.inventory.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 库存预占请求（RPC 契约，all-or-nothing）。
 *
 * <p>{@code tenantId}/{@code shopId} 仅 C 端入口（{@code InventoryOrderRpcService}）
 * 使用：消费者 token 无租户上下文，由调用方（订单服务）显式传入，
 * Provider 侧做 shop↔tenant 归属校验。B 端入口忽略这两个字段，
 * 租户上下文由登录 token 推导。</p>
 */
@Data
public class ReserveStockRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 下单租户（仅 C 端入口必填） */
    private Long tenantId;

    /** 下单店铺（仅 C 端入口必填，>0） */
    private Long shopId;

    private String orderNo;

    private List<ReserveOrderLineRpc> lines;

    /** 过期时间，缺省为当前时间 + 30 分钟；必须晚于当前时间 */
    private LocalDateTime expireAt;
}
