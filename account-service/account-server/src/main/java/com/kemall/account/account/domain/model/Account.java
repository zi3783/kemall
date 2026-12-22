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
        if (ownerId <= 0) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_OWNER_TYPE_INVALID,
                    Map.of("ownerId", String.valueOf(ownerId)));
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
