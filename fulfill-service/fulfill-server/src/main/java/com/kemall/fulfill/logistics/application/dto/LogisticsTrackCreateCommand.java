package com.kemall.fulfill.logistics.application.dto;

import java.time.LocalDateTime;

/**
 * 店铺手工录入物流轨迹命令。
 */
public record LogisticsTrackCreateCommand(long tenantId,
                                          long shopId,
                                          String fulfillmentNo,
                                          String shipmentNo,
                                          String trackStatus,
                                          String trackDescription,
                                          String location,
                                          LocalDateTime occurredAt) {
}
