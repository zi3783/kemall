package com.kemall.seckill.preheat.application.dto;

import java.time.LocalDateTime;

/**
 * 预热结果。
 */
public record PreheatResult(long activityId,
                            int skuCount,
                            int bucketCount,
                            long totalQuota,
                            LocalDateTime publishedAt) {
}
