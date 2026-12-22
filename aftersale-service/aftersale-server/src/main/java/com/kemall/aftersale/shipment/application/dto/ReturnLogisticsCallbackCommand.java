package com.kemall.aftersale.shipment.application.dto;

import java.time.LocalDateTime;

/**
 * 退货物流回调命令（物流服务商回调，验签后进入应用层）。
 */
public record ReturnLogisticsCallbackCommand(String carrierCode,
                                             String trackingNo,
                                             String providerEventId,
                                             String trackStatus,
                                             String description,
                                             String location,
                                             LocalDateTime occurredAt,
                                             String rawPayload) {
}
