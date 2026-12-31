package com.kemall.seckill.error;

import com.kemall.common.contract.error.ErrorCode;

/**
 * 秒杀服务错误码（码段 62000）。
 *
 * <p>HTTP 状态按 {@code code / 100} 推导不适用本码段（620xx → 400），
 * 因此显式给出：冲突类 409、资源缺失 404、能力受限 403，其余 400/500。</p>
 */
public enum SeckillErrorCode implements ErrorCode {

    ACTIVITY_NOT_FOUND(62001, "秒杀活动不存在", 404),
    ACTIVITY_STATUS_INVALID(62002, "活动当前状态不允许该操作", 409),
    ACTIVITY_TIME_INVALID(62003, "活动时间不合法", 400),
    ACTIVITY_DUPLICATE(62004, "同一时间窗口内已存在同名活动", 409),

    SKU_QUOTA_NOT_FOUND(62010, "秒杀商品配额不存在", 404),
    SKU_QUOTA_DUPLICATE(62011, "该 SKU 已配置在本活动中", 409),
    SKU_QUOTA_INVALID(62012, "秒杀商品配额参数不合法", 400),
    SKU_QUOTA_NOT_READY(62013, "活动未发布或没有可用的秒杀商品", 409),

    PREHEAT_FAILED(62020, "预热失败，请稍后重试", 500),

    SECKILL_SKU_NOT_ON_SALE(62030, "秒杀商品不存在或未发布", 404),
    SECKILL_NOT_STARTED(62031, "秒杀尚未开始", 400),
    SECKILL_ENDED(62032, "秒杀已结束", 400),
    SECKILL_SOLD_OUT(62033, "商品已售罄", 400),
    SECKILL_LIMIT_EXCEEDED(62034, "超过每人限购数量", 400),

    REQUEST_NOT_FOUND(62040, "抢购请求不存在", 404),
    REQUEST_PROCESSING(62041, "同一抢购请求正在处理中，请稍后查询", 409),
    REQUEST_IDEMPOTENT_CONFLICT(62042, "同一请求号已用于其他秒杀商品", 409),
    REQUEST_PARAM_INVALID(62043, "抢购参数不合法", 400),
    REQUEST_RESULT_UNKNOWN(62044, "库存扣减结果未知，请稍后查询", 409),

    STOCK_BUCKET_ABNORMAL(62050, "库存桶状态异常，请联系运营核账", 500),
    LIMIT_STATE_ABNORMAL(62051, "限购状态异常，请联系运营核账", 500),
    ;

    private final Integer code;

    private final String message;

    private final int httpStatus;

    SeckillErrorCode(Integer code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    @Override
    public Integer getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
