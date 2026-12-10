package com.kemall.iam.api.rpc.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 店铺-租户归属信息（RPC 契约）。
 *
 * <p>供内部服务校验调用方传入的 shopId 与 tenantId 的归属关系及双方状态，
 * 替代登录态推导（消费者 token 无 tenantId/shopId）。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShopTenancyRpcInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long shopId;

    /** 店铺所属租户 */
    private Long tenantId;

    /** 店铺状态：1 正常 2 停用（见 ShopStatus） */
    private Integer shopStatus;

    /** 租户状态：1 正常 2 冻结（见 TenantStatus） */
    private Integer tenantStatus;
}
