package com.kemall.inventory.api.dto.reservation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 库存预占请求（all-or-nothing：任一行可用量不足则整体失败）。
 */
@Data
public class ReserveStockRequest {

    @NotBlank(message = "订单号不能为空")
    private String orderNo;

    @NotEmpty(message = "订单行不能为空")
    @Valid
    private List<ReserveOrderLine> lines;

    /** 过期时间，缺省为当前时间 + 30 分钟；必须晚于当前时间 */
    private LocalDateTime expireAt;
}
