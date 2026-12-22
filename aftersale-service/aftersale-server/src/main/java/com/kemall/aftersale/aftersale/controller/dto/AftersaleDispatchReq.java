package com.kemall.aftersale.aftersale.controller.dto;

import com.kemall.aftersale.aftersale.application.dto.AftersaleDispatchCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 填写退货物流请求体（消费者端，包裹 10 待寄出 → 20 运输中）。
 */
@Data
public class AftersaleDispatchReq {

    @Schema(description = "承运商编码")
    private String carrierCode;

    @Schema(description = "承运商名称")
    private String carrierName;

    @Schema(description = "运单号")
    private String trackingNo;

    /**
     * 转应用命令（shopId 由售后单定位后回填）。
     */
    public AftersaleDispatchCommand toCommand(long tenantId, long userId,
                                              String aftersaleNo, String returnNo,
                                              String idempotencyKey) {
        return new AftersaleDispatchCommand(tenantId, userId, 0L, aftersaleNo, returnNo,
                carrierCode, carrierName, trackingNo, idempotencyKey);
    }
}
