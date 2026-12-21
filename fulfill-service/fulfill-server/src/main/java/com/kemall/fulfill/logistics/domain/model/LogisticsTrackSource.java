package com.kemall.fulfill.logistics.domain.model;

import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;

import java.util.Map;

/**
 * 物流轨迹来源（logistics_track.source_type）。
 */
public enum LogisticsTrackSource {

    /** 物流服务商回调 */
    CALLBACK(1),

    /** 主动查询物流服务商 */
    QUERY(2),

    /** 店铺人工录入 */
    MANUAL(3),
    ;

    private final int code;

    LogisticsTrackSource(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static LogisticsTrackSource fromCode(Integer code) {
        if (code != null) {
            for (LogisticsTrackSource source : values()) {
                if (source.code == code) {
                    return source;
                }
            }
        }
        throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PAYLOAD_INVALID,
                Map.of("sourceType", String.valueOf(code)));
    }
}
