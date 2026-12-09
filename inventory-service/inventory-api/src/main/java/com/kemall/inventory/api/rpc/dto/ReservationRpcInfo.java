package com.kemall.inventory.api.rpc.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 预占单信息（RPC 契约，含分配明细快照）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReservationRpcInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long tenantId;

    /** 下单店铺 */
    private Long shopId;

    private String reservationNo;

    private String orderNo;

    /** 状态：1预占中 2已扣减 3已释放 4已过期 */
    private Integer status;

    private LocalDateTime expireAt;

    private LocalDateTime reservedAt;

    private LocalDateTime deductedAt;

    private LocalDateTime releasedAt;

    private LocalDateTime expiredAt;

    private LocalDateTime createdAt;

    /** 分配明细 */
    private List<ReservationItemRpcInfo> items;
}
