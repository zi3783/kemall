package com.kemall.fulfill.logistics.domain.model;

import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.fulfillment.domain.model.ShipmentStatus;

import java.util.Map;

/**
 * 物流节点状态编码（logistics_track.track_status）。
 *
 * <p>只登记 V1 会推进包裹状态的标准节点；服务商返回的其它编码统一按 47032 拒绝，
 * 避免未知节点把包裹状态推错。目标状态用于包裹状态单向推进。</p>
 */
public enum LogisticsTrackStatus {

    /** 已揽收 → 40 运输中 */
    COLLECTED("COLLECTED", ShipmentStatus.IN_TRANSIT),

    /** 运输中 → 40 运输中 */
    IN_TRANSIT("IN_TRANSIT", ShipmentStatus.IN_TRANSIT),

    /** 派送中 → 50 派送中 */
    OUT_FOR_DELIVERY("OUT_FOR_DELIVERY", ShipmentStatus.DELIVERING),

    /** 已签收 → 60 已签收（由签收服务统一处理，不在轨迹推进中直接改状态） */
    SIGNED("SIGNED", ShipmentStatus.RECEIVED),

    /** 物流异常 → 70 异常（仅标记，不改变履约进度） */
    EXCEPTION("EXCEPTION", ShipmentStatus.EXCEPTION),
    ;

    private final String code;

    private final ShipmentStatus targetStatus;

    LogisticsTrackStatus(String code, ShipmentStatus targetStatus) {
        this.code = code;
        this.targetStatus = targetStatus;
    }

    public String code() {
        return code;
    }

    public ShipmentStatus targetStatus() {
        return targetStatus;
    }

    /**
     * 解析节点编码（大小写不敏感），未知编码返回 47032。
     */
    public static LogisticsTrackStatus fromCode(String code) {
        if (code != null) {
            for (LogisticsTrackStatus status : values()) {
                if (status.code.equalsIgnoreCase(code.trim())) {
                    return status;
                }
            }
        }
        throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PAYLOAD_INVALID,
                Map.of("trackStatus", String.valueOf(code)));
    }
}
