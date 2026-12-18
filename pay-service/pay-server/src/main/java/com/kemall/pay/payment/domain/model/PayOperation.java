package com.kemall.pay.payment.domain.model;

/**
 * 幂等操作类型（pay_db.idempotency_record.operation）。
 *
 * <p>创建与关单两条路径各自登记一个标记行，标记行的唯一键
 * （tenant_id, operation, idempotency_key）既是幂等依据，也是两类意图的可见载体：
 * 创建路径在插入支付单之后<b>锁定读</b>{@link #CLOSE_PAYMENT} 标记，
 * 关单路径登记标记后<b>锁定读</b> payment 行，二者在唯一索引上互相阻塞，
 * 因此不依赖任何时间窗口即可收敛为确定结果。</p>
 */
public final class PayOperation {

    /** 创建支付单（幂等键 = 订单号） */
    public static final String CREATE_PAYMENT = "CREATE_PAYMENT";

    /** 关闭支付单（幂等键 = 订单号，与创建共用同一业务身份） */
    public static final String CLOSE_PAYMENT = "CLOSE_PAYMENT";

    /** 发起支付执行（幂等键 = paymentNo + attemptNo） */
    public static final String EXECUTE_PAYMENT = "EXECUTE_PAYMENT";

    /** 重新支付（幂等键 = 订单号 + 重付序号） */
    public static final String REPAY_PAYMENT = "REPAY_PAYMENT";

    /** 发起退款（幂等键 = 调用方退款幂等键，业务身份 = tenant + trade_refund_order_id） */
    public static final String CREATE_REFUND = "CREATE_REFUND";

    private PayOperation() {
    }
}
