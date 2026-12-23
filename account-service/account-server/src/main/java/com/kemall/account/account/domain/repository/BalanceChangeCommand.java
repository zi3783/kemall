package com.kemall.account.account.domain.repository;

import java.time.LocalDateTime;

/**
 * 余额变动命令（资金命令的余额落库入参）。
 *
 * <p>前置条件：调用方已通过行锁读取账户并完成领域校验；{@code expectedVersion}
 * 取自行锁内读到的版本，条件更新未命中即视为并发冲突（53019）。</p>
 *
 * @param op      变动操作
 * @param amount  发生额（恒为正，方向由 op 表达）
 */
public record BalanceChangeCommand(
        long tenantId,
        long shopId,
        long accountId,
        BalanceOp op,
        long amount,
        long expectedVersion,
        LocalDateTime now
) {
}
