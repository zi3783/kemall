package com.kemall.inventory.reservation.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 预占主记录持久化对象（stock_reservation）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("stock_reservation")
public class StockReservationPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    /** 下单店铺（>0） */
    private Long shopId;

    private String reservationNo;

    private String orderNo;

    /** 1预占中 2已扣减 3已释放 4已过期 */
    private Integer status;

    private LocalDateTime expireAt;

    private LocalDateTime reservedAt;

    private LocalDateTime deductedAt;

    private LocalDateTime releasedAt;

    private LocalDateTime expiredAt;
}
