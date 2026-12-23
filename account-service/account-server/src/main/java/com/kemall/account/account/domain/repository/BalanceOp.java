package com.kemall.account.account.domain.repository;

/**
 * 余额变动操作（与 AccountMapper 五类条件 UPDATE 一一对应）。
 */
public enum BalanceOp {

    /** 入金：可用 + 总额 + 累计收入 */
    CREDIT,

    /** 出金：可用 - 总额 - 累计支出 + */
    DEBIT,

    /** 冻结：可用 → 冻结，总额不变 */
    FREEZE,

    /** 核销冻结：冻结 - 总额 - 累计支出 + */
    CAPTURE,

    /** 解冻：冻结 → 可用，总额不变 */
    RELEASE,
    ;
}
