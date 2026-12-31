package com.kemall.seckill.activity.application.dto;

import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.error.SeckillErrorCode;

import java.time.LocalDateTime;

/**
 * 活动创建/修改命令。
 */
public record ActivityUpsertCommand(String activityName,
                                    String currency,
                                    LocalDateTime startAt,
                                    LocalDateTime endAt,
                                    LocalDateTime preheatAt,
                                    String description) {

    public void validate() {
        if (activityName == null || activityName.isBlank() || activityName.length() > 128) {
            throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, "activityName", activityName);
        }
        if (currency == null || currency.length() != 3) {
            throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, "currency", currency);
        }
        if (startAt == null || endAt == null) {
            throw SeckillBusinessException.of(SeckillErrorCode.ACTIVITY_TIME_INVALID, "startAt",
                    String.valueOf(startAt) + "/" + endAt);
        }
        if (!endAt.isAfter(startAt)) {
            throw SeckillBusinessException.of(SeckillErrorCode.ACTIVITY_TIME_INVALID, "endAt", endAt);
        }
        if (preheatAt != null && !preheatAt.isBefore(startAt)) {
            throw SeckillBusinessException.of(SeckillErrorCode.ACTIVITY_TIME_INVALID, "preheatAt", preheatAt);
        }
    }
}
