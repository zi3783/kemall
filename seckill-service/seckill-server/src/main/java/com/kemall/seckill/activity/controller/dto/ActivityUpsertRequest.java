package com.kemall.seckill.activity.controller.dto;

import java.time.LocalDateTime;

/**
 * 活动创建/修改请求体（时间格式 ISO-8601，例如 2026-12-30T20:00:00）。
 */
public record ActivityUpsertRequest(String activityName,
                                    String currency,
                                    LocalDateTime startAt,
                                    LocalDateTime endAt,
                                    LocalDateTime preheatAt,
                                    String description) {
}
