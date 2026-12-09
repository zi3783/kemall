package com.kemall.inventory.api.dto.reservation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 预占订单行。
 */
@Data
public class ReserveOrderLine {

    @NotBlank(message = "订单行号不能为空")
    private String orderLineNo;

    @NotNull(message = "SKU ID 不能为空")
    private Long skuId;

    /** 预占数量，>0 */
    private Long quantity;
}
