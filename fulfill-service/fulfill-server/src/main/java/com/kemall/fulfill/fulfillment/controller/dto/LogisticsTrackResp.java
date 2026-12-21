package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.logistics.domain.model.LogisticsTrack;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物流轨迹响应。
 */
@Data
@Builder
public class LogisticsTrackResp {

    private Long id;

    private String trackStatus;

    private String trackDescription;

    private String location;

    private LocalDateTime occurredAt;

    private LocalDateTime receivedAt;

    /** 1物流回调 2主动查询 3人工录入 */
    private Integer sourceType;

    public static LogisticsTrackResp from(LogisticsTrack track) {
        return LogisticsTrackResp.builder()
                .id(track.getId())
                .trackStatus(track.getTrackStatus())
                .trackDescription(track.getTrackDescription())
                .location(track.getLocation())
                .occurredAt(track.getOccurredAt())
                .receivedAt(track.getReceivedAt())
                .sourceType(track.getSourceType() == null ? null : track.getSourceType().code())
                .build();
    }
}
