package com.kemall.fulfill.logistics.domain.model;

import com.kemall.common.contract.util.Digests;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 物流轨迹（logistics_track）：包裹的一次物流节点事件。
 *
 * <p>幂等身份 = (tenant_id, carrier_code, provider_event_id)：服务商给事件 ID 时直接使用，
 * 未给时使用规范化事件指纹 {@code FP:{sha256(carrier_code|tracking_no|track_status|occurred_at)}}，
 * 由唯一键兜底去重。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LogisticsTrack {

    /** 事件指纹前缀 */
    public static final String FINGERPRINT_PREFIX = "FP:";

    /** provider_event_id 列长度上限 */
    private static final int PROVIDER_EVENT_ID_MAX_LENGTH = 128;

    private static final DateTimeFormatter OCCURRED_AT_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS");

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long shipmentId;

    private String carrierCode;

    private String trackingNo;

    /** 服务商事件 ID 或事件指纹 FP:{sha256} */
    private String providerEventId;

    private String trackStatus;

    private String trackDescription;

    private String location;

    private LocalDateTime occurredAt;

    private LocalDateTime receivedAt;

    private LogisticsTrackSource sourceType;

    /** 服务商原始报文（JSON 字符串） */
    private String rawPayload;

    private LocalDateTime createdAt;

    /**
     * 新建轨迹：provider_event_id 为空时按事件指纹补齐。
     */
    public static LogisticsTrack create(Long id, Long tenantId, Long shopId, Long shipmentId,
                                        String carrierCode, String trackingNo, String providerEventId,
                                        String trackStatus, String trackDescription, String location,
                                        LocalDateTime occurredAt, LogisticsTrackSource sourceType,
                                        String rawPayload) {
        String eventId = providerEventId == null || providerEventId.isBlank()
                ? fingerprint(carrierCode, trackingNo, trackStatus, occurredAt)
                : providerEventId.trim();
        if (eventId.length() > PROVIDER_EVENT_ID_MAX_LENGTH) {
            // 超长事件 ID 直接拒绝，避免唯一键截断后误判重复
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PAYLOAD_INVALID,
                    Map.of("providerEventId", eventId));
        }
        return LogisticsTrack.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .shipmentId(shipmentId)
                .carrierCode(carrierCode)
                .trackingNo(trackingNo)
                .providerEventId(eventId)
                .trackStatus(trackStatus)
                .trackDescription(trackDescription)
                .location(location)
                .occurredAt(occurredAt)
                .receivedAt(LocalDateTime.now())
                .sourceType(sourceType)
                .rawPayload(rawPayload)
                .build();
    }

    /**
     * 事件指纹：服务商未提供事件 ID 时的规范化去重键。
     */
    public static String fingerprint(String carrierCode, String trackingNo, String trackStatus,
                                     LocalDateTime occurredAt) {
        String raw = nullSafe(carrierCode) + '|' + nullSafe(trackingNo) + '|' + nullSafe(trackStatus)
                + '|' + (occurredAt == null ? "" : occurredAt.format(OCCURRED_AT_FORMATTER));
        return FINGERPRINT_PREFIX + Digests.sha256Hex(raw);
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
