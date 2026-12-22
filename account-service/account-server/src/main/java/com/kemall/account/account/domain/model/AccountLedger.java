package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 不可变资金账本（account_ledger）。
 *
 * <p>一笔交易对应一条（sequence_no=1）或多条账本记录，记录该笔交易造成的余额快照：
 * {@code total_delta = available_delta + frozen_delta}，
 * {@code total_balance = available_balance + frozen_balance}，金额均非负（除增量）。
 * 账本只追加、不修改（表无 updated_at）。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountLedger {

    private Long id;

    private long tenantId;

    private long shopId;

    private long accountId;

    private long transactionId;

    private String transactionNo;

    /** 交易内账本序号（从 1 开始） */
    private int sequenceNo;

    private TransactionType transactionType;

    /** 可用余额增量（正=增，负=减） */
    private long availableDelta;

    /** 冻结余额增量（正=增，负=减） */
    private long frozenDelta;

    /** 总额增量 = availableDelta + frozenDelta */
    private long totalDelta;

    /** 变动后可用余额 */
    private long availableBalance;

    /** 变动后冻结余额 */
    private long frozenBalance;

    /** 变动后总额 */
    private long totalBalance;

    private String currency;

    private String businessType;

    private String businessNo;

    private String remark;

    private LocalDateTime createdAt;

    /**
     * 总额增量 = 可用增量 + 冻结增量。
     */
    public static long totalDeltaOf(long availableDelta, long frozenDelta) {
        return Math.addExact(availableDelta, frozenDelta);
    }

    /**
     * 账本不变式：总额增量守恒、余额非负且总额 = 可用 + 冻结。
     */
    public void assertInvariant() {
        boolean valid;
        try {
            valid = totalDelta == totalDeltaOf(availableDelta, frozenDelta)
                    && availableBalance >= 0L && frozenBalance >= 0L && totalBalance >= 0L
                    && totalBalance == Money.addExact(availableBalance, frozenBalance)
                    && sequenceNo > 0;
        } catch (ArithmeticException e) {
            valid = false;
        }
        if (!valid) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_BALANCE_INVARIANT_BROKEN,
                    Map.of("transactionNo", String.valueOf(transactionNo),
                            "sequenceNo", String.valueOf(sequenceNo)));
        }
    }
}
