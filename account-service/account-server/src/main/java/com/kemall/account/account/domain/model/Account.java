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
 * 账户聚合根（account）。
 *
 * <p>唯一性：同一（租户, 店铺, 归属类型, 归属 ID, 账户类型, 币种）只允许一个账户
 * （uk_account_owner）；余额三字段恒满足 {@code total = available + frozen} 且均非负
 * （DB CHECK + {@link #assertBalanceInvariant()} 双重保证）。</p>
 *
 * <p>version 为乐观锁版本，同时作为 Outbox 事件 aggregate_version 供下游排序去重。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Account {

    private Long id;

    private long tenantId;

    private long shopId;

    private String accountNo;

    private AccountOwnerType ownerType;

    private long ownerId;

    private AccountType accountType;

    /** ISO 4217 三位大写币种 */
    private String currency;

    private AccountStatus status;

    private long availableBalance;

    private long frozenBalance;

    private long totalBalance;

    private long totalIncome;

    private long totalExpense;

    private long version;

    private LocalDateTime openedAt;

    private LocalDateTime closedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 开户（余额清零、状态正常、版本 0）。
     */
    public static Account open(Long id, long tenantId, long shopId, String accountNo,
                               AccountOwnerType ownerType, long ownerId, AccountType accountType,
                               String currency, LocalDateTime now) {
        if (accountNo == null || accountNo.isBlank()) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_AMOUNT_INVALID,
                    Map.of("rule", "accountNo required"));
        }
        if (ownerType == null) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_OWNER_TYPE_INVALID,
                    Map.of("rule", "ownerType required"));
        }
        // 平台账户无具体归属主体，ownerId 固定为 0；其余归属必须携带正数主体 ID
        boolean ownerValid = ownerType == AccountOwnerType.PLATFORM ? ownerId == 0L : ownerId > 0L;
        if (!ownerValid) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_OWNER_TYPE_INVALID,
                    Map.of("ownerType", String.valueOf(ownerType.code()),
                            "ownerId", String.valueOf(ownerId)));
        }
        if (accountType == null) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_TYPE_INVALID,
                    Map.of("rule", "accountType required"));
        }
        return Account.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .accountNo(accountNo)
                .ownerType(ownerType)
                .ownerId(ownerId)
                .accountType(accountType)
                .currency(Money.normalizeCurrency(currency))
                .status(AccountStatus.ACTIVE)
                .availableBalance(0L)
                .frozenBalance(0L)
                .totalBalance(0L)
                .totalIncome(0L)
                .totalExpense(0L)
                .version(0L)
                .openedAt(now)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    public boolean isActive() {
        return status != null && status.isActive();
    }

    public boolean isClosed() {
        return status != null && status.isClosed();
    }

    /**
     * 冻结账户：仅 正常 → 冻结（出金受限，入金仍允许）。
     */
    public void freeze(LocalDateTime now) {
        if (status != AccountStatus.ACTIVE) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_STATUS_INVALID,
                    Map.of("accountId", String.valueOf(id),
                            "status", String.valueOf(status == null ? null : status.code()),
                            "action", "FREEZE"));
        }
        this.status = AccountStatus.FROZEN;
        this.updatedAt = now;
    }

    /**
     * 解冻账户：仅 冻结 → 正常。
     */
    public void unfreeze(LocalDateTime now) {
        if (status != AccountStatus.FROZEN) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_STATUS_INVALID,
                    Map.of("accountId", String.valueOf(id),
                            "status", String.valueOf(status == null ? null : status.code()),
                            "action", "UNFREEZE"));
        }
        this.status = AccountStatus.ACTIVE;
        this.updatedAt = now;
    }

    /**
     * 关闭账户（终态）：要求可用余额与冻结金额均为零。
     */
    public void close(LocalDateTime now) {
        if (status == AccountStatus.CLOSED) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_STATUS_INVALID,
                    Map.of("accountId", String.valueOf(id), "action", "CLOSE"));
        }
        if (availableBalance != 0L || frozenBalance != 0L) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_CLOSE_BALANCE_NOT_ZERO,
                    Map.of("accountId", String.valueOf(id),
                            "available", String.valueOf(availableBalance),
                            "frozen", String.valueOf(frozenBalance)));
        }
        this.status = AccountStatus.CLOSED;
        this.closedAt = now;
        this.updatedAt = now;
    }

    // ------------------------------------------------------------------
    // 余额变动（资金命令）。以下方法只做前置校验并在内存中推进余额，
    // 实际落库由 AccountMapper 的条件 UPDATE（状态限定 + 余额守卫 + version）原子完成；
    // 行锁内的领域校验失败即拒绝，SQL 守卫为并发兜底。
    // ------------------------------------------------------------------

    /**
     * 入金（充值 / 退款 / 调增）：可用与总额同增，累计收入增加。
     * 冻结账户仍允许入金（allowsCredit），已关闭账户禁止。
     */
    public void credit(long amount, LocalDateTime now) {
        assertAmountPositive(amount);
        if (!status.allowsCredit()) {
            throw statusDenied("CREDIT");
        }
        availableBalance = Money.addExact(availableBalance, amount);
        totalBalance = Money.addExact(totalBalance, amount);
        totalIncome = Money.addExact(totalIncome, amount);
        assertBalanceInvariant();
        this.updatedAt = now;
    }

    /**
     * 出金（扣款 / 调减）：仅正常账户，可用余额必须充足；可用与总额同减，累计支出增加。
     */
    public void debit(long amount, LocalDateTime now) {
        assertAmountPositive(amount);
        if (!status.allowsDebit()) {
            throw statusDenied("DEBIT");
        }
        if (availableBalance < amount) {
            throw insufficient();
        }
        availableBalance -= amount;
        totalBalance -= amount;
        totalExpense = Money.addExact(totalExpense, amount);
        assertBalanceInvariant();
        this.updatedAt = now;
    }

    /**
     * 冻结资金（下单预占）：仅正常账户（冻结属潜在出金），可用余额充足；
     * 可用转冻结，总额不变。与状态维度的 {@link #freeze(LocalDateTime)}（账户冻结）无关。
     */
    public void freezeBalance(long amount, LocalDateTime now) {
        assertAmountPositive(amount);
        if (!status.allowsDebit()) {
            throw statusDenied("FREEZE");
        }
        if (availableBalance < amount) {
            throw insufficient();
        }
        availableBalance -= amount;
        frozenBalance = Money.addExact(frozenBalance, amount);
        assertBalanceInvariant();
        this.updatedAt = now;
    }

    /**
     * 核销冻结资金（订单完成扣款）：冻结余额扣减、总额扣减、累计支出增加。
     * 冻结资金在下单时已锁定，核销对冻结/正常账户均允许，已关闭账户禁止。
     */
    public void captureFrozen(long amount, LocalDateTime now) {
        assertAmountPositive(amount);
        if (status == AccountStatus.CLOSED) {
            throw statusDenied("CAPTURE");
        }
        if (frozenBalance < amount) {
            throw frozenInsufficient();
        }
        frozenBalance -= amount;
        totalBalance -= amount;
        totalExpense = Money.addExact(totalExpense, amount);
        assertBalanceInvariant();
        this.updatedAt = now;
    }

    /**
     * 解冻资金（取消订单回退）：冻结转回可用，总额不变；已关闭账户禁止。
     */
    public void releaseFrozen(long amount, LocalDateTime now) {
        assertAmountPositive(amount);
        if (status == AccountStatus.CLOSED) {
            throw statusDenied("RELEASE");
        }
        if (frozenBalance < amount) {
            throw frozenInsufficient();
        }
        frozenBalance -= amount;
        availableBalance = Money.addExact(availableBalance, amount);
        assertBalanceInvariant();
        this.updatedAt = now;
    }

    private void assertAmountPositive(long amount) {
        if (amount <= 0L) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_AMOUNT_INVALID,
                    Map.of("accountId", String.valueOf(id), "amount", String.valueOf(amount)));
        }
    }

    private AccountBusinessException statusDenied(String action) {
        return new AccountBusinessException(AccountErrorCode.ACCOUNT_STATUS_INVALID,
                Map.of("accountId", String.valueOf(id),
                        "status", String.valueOf(status == null ? null : status.code()),
                        "action", action));
    }

    private AccountBusinessException insufficient() {
        return new AccountBusinessException(AccountErrorCode.ACCOUNT_BALANCE_INSUFFICIENT,
                Map.of("accountId", String.valueOf(id), "available", String.valueOf(availableBalance)));
    }

    private AccountBusinessException frozenInsufficient() {
        return new AccountBusinessException(AccountErrorCode.ACCOUNT_FROZEN_BALANCE_INSUFFICIENT,
                Map.of("accountId", String.valueOf(id), "frozen", String.valueOf(frozenBalance)));
    }

    public Money available() {
        return Money.of(availableBalance, currency);
    }

    public Money frozen() {
        return Money.of(frozenBalance, currency);
    }

    public Money total() {
        return Money.of(totalBalance, currency);
    }

    /**
     * 余额守恒校验：三金额非负、总额等于可用 + 冻结、累计收支非负、版本非负。
     */
    public void assertBalanceInvariant() {
        boolean valid;
        try {
            valid = availableBalance >= 0L && frozenBalance >= 0L && totalBalance >= 0L
                    && totalBalance == Money.addExact(availableBalance, frozenBalance)
                    && totalIncome >= 0L && totalExpense >= 0L && version >= 0L;
        } catch (ArithmeticException e) {
            valid = false;
        }
        if (!valid) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_BALANCE_INVARIANT_BROKEN,
                    Map.of("accountId", String.valueOf(id),
                            "available", String.valueOf(availableBalance),
                            "frozen", String.valueOf(frozenBalance),
                            "total", String.valueOf(totalBalance)));
        }
    }
}
