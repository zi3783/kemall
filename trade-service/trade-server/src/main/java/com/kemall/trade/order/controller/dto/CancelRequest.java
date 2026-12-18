package com.kemall.trade.order.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 取消请求。
 */
@Data
@Schema(description = "取消请求")
public class CancelRequest {

    @Schema(description = "取消原因类型：1超时关闭 2用户取消 3商家取消 4平台取消")
    private Integer reasonType;

    @Schema(description = "取消原因说明")
    private String reason;
}
