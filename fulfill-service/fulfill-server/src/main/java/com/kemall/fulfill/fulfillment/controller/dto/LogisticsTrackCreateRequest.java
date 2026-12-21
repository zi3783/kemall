package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.logistics.application.dto.LogisticsTrackCreateCommand;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 店铺手工录入物流轨迹请求。
 */
@Data
public class LogisticsTrackCreateRequest {

    /** COLLECTED / IN_TRANSIT / OUT_FOR_DELIVERY / SIGNED / EXCEPTION */
    private String trackStatus;

    private String trackDescription;

    private String location;

    private LocalDateTime occurredAt;

    public LogisticsTrackCreateCommand toCommand(long tenantId, long shopId, String fulfillmentNo,
                                                 String shipmentNo) {
        return new LogisticsTrackCreateCommand(tenantId, shopId, fulfillmentNo, shipmentNo,
                trackStatus, trackDescription, location, occurredAt);
    }
}
