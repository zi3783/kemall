package com.kemall.aftersale.aftersale.domain.model;

import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;

import java.util.Map;
import java.util.Set;

/**
 * 售后单状态机（aftersale_order.status）。
 *
 * <pre>
 * 10 申请中 → 20 审核通过 / 30 审核拒绝 / 120 取消（消费者撤回）
 * 20 审核通过 → 40 等待退货（type=2）/ 90 退款中（type=1 直进退款编排）/ 120 取消
 * 40 等待退货 → 50 退货运输中（填写物流）/ 120 取消
 * 50 退货运输中 → 60 待验收（物流签收，签收≠验收）
 * 60 待验收 → 80 处理中（验收入库）/ 70 验收不通过（全部拒绝）
 * 70 验收不通过 → 80 处理中（重新协商人工处理）
 * 80 处理中 → 90 退款中（退款编排发起）
 * 90 退款中 → 110 完成（全部退款成功）/ 80 处理中（退款失败回滚，可重新发起）
 * 终态：30 拒绝 / 110 完成 / 120 取消
 * </pre>
 */
public enum AftersaleStatus {

    /** 申请中 */
    APPLYING(10),

    /** 审核通过 */
    APPROVED(20),

    /** 审核拒绝 */
    REJECTED(30),

    /** 等待退货（审核通过且 type=2） */
    WAIT_RETURN(40),

    /** 退货运输中 */
    RETURN_SHIPPING(50),

    /** 待验收（退货已签收） */
    WAIT_INSPECTION(60),

    /** 验收不通过 */
    INSPECTION_REJECTED(70),

    /** 处理中（验收入库后，准备/等待退款编排） */
    PROCESSING(80),

    /** 退款中 */
    REFUNDING(90),

    /** 完成 */
    COMPLETED(110),

    /** 取消 */
    CANCELLED(120),
    ;

    private final int code;

    AftersaleStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static AftersaleStatus fromCode(Integer code) {
        if (code == null) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_STATUS_INVALID);
        }
        for (AftersaleStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_STATUS_INVALID,
                Map.of("status", String.valueOf(code)));
    }

    public boolean isTerminal() {
        return this == REJECTED || this == COMPLETED || this == CANCELLED;
    }

    /**
     * 状态机迁移校验（非法迁移直接抛业务异常）。
     */
    public void assertCanTransitionTo(AftersaleStatus target) {
        if (!ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(target)) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_STATUS_INVALID,
                    Map.of("from", String.valueOf(this.code), "to", String.valueOf(target.code)));
        }
    }

    private static final Map<AftersaleStatus, Set<AftersaleStatus>> ALLOWED_TRANSITIONS = Map.of(
            APPLYING, Set.of(APPROVED, REJECTED, CANCELLED),
            APPROVED, Set.of(WAIT_RETURN, REFUNDING, CANCELLED),
            WAIT_RETURN, Set.of(RETURN_SHIPPING, CANCELLED),
            RETURN_SHIPPING, Set.of(WAIT_INSPECTION),
            WAIT_INSPECTION, Set.of(PROCESSING, INSPECTION_REJECTED),
            INSPECTION_REJECTED, Set.of(PROCESSING),
            PROCESSING, Set.of(REFUNDING),
            REFUNDING, Set.of(COMPLETED, PROCESSING)
    );
}
