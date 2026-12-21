package com.kemall.fulfill.logistics.domain.gateway;

import java.time.LocalDateTime;

/**
 * 物流服务商返回的单个节点事件。
 *
 * @param providerEventId 服务商事件 ID（可为空，落库时按事件指纹补齐）
 * @param trackStatus     节点状态编码（COLLECTED / IN_TRANSIT / OUT_FOR_DELIVERY / SIGNED / EXCEPTION）
 * @param trackDescription 节点描述
 * @param location        节点位置
 * @param occurredAt      节点发生时间
 */
public record LogisticsProviderEvent(String providerEventId,
                                     String trackStatus,
                                     String trackDescription,
                                     String location,
                                     LocalDateTime occurredAt) {
}
