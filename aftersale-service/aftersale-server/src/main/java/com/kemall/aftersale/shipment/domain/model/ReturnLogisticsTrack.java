package com.kemall.aftersale.shipment.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 退货物流轨迹（return_logistics_track，双幂等去重）。
 *
 * <p>去重双通道：物流商原始事件 ID（provider_event_id）或本系统生成的事件
 * SHA-256 指纹（event_fingerprint），DB CHECK 二者至少其一非空，
 * 均有独立唯一键兜底重复回调。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnLogisticsTrack {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long returnShipmentId;

    /** 物流商原始事件 ID（可空） */
    private String providerEventId;

    /** 本系统生成的事件 SHA-256 指纹（可空） */
    private String eventFingerprint;

    private String trackStatus;

    private String description;

    private String location;

    private LocalDateTime occurredAt;

    /** 接收时间 */
    private LocalDateTime receivedAt;

    /** 原始回调载荷（JSON 字符串） */
    private String rawPayload;
}
