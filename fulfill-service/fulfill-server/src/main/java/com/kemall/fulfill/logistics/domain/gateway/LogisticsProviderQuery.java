package com.kemall.fulfill.logistics.domain.gateway;

import java.time.LocalDateTime;

/**
 * 物流服务商查询请求。
 */
public record LogisticsProviderQuery(String carrierCode, String trackingNo, LocalDateTime shippedAt) {
}
