package com.kemall.seckill.api.contract;

/**
 * 抢购请求状态（写入 {@code seckill:req:{requestNo}}）。
 *
 * <p>trade 消费侧只认 {@link #SUCCEEDED}（{@code "1"}），其余状态一律丢弃消息：</p>
 * <ul>
 *   <li>{@link #PROCESSING}：Lua 之外的编排阶段（限购预占/逐桶扣减）尚未结束，或结果未知待核账；</li>
 *   <li>{@link #ORDERED}：trade 已据此请求生成订单（当前由 trade 侧幂等键保证，本期不写回）；</li>
 *   <li>{@link #SOLD_OUT}：所有库存桶均返回库存不足，限购额度已释放；</li>
 *   <li>{@link #FAILED}：超限购/参数非法/桶异常等失败终态，限购额度已释放（结果未知场景不会落到该状态）。</li>
 * </ul>
 */
public enum SeckillRequestStatus {

    PROCESSING("0", "处理中"),
    SUCCEEDED("1", "抢购成功"),
    ORDERED("2", "已下单"),
    SOLD_OUT("3", "售罄"),
    FAILED("4", "失败"),
    ;

    private final String code;

    private final String label;

    SeckillRequestStatus(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    /**
     * 是否终态（非处理中）。
     */
    public boolean terminal() {
        return this != PROCESSING;
    }

    public static SeckillRequestStatus of(String code) {
        for (SeckillRequestStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return PROCESSING;
    }
}
