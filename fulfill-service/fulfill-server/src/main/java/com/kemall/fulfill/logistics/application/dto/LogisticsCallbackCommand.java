package com.kemall.fulfill.logistics.application.dto;

import java.time.LocalDateTime;

/**
 * 物流服务商回调命令（已验签的报文解析结果）。
 */
public record LogisticsCallbackCommand(String carrierCode,
                                       String trackingNo,
                                       String providerEventId,
                                       String trackStatus,
                                       String trackDescription,
                                       String location,
                                       LocalDateTime occurredAt,
                                       String rawPayload) {
}
