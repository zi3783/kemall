package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * 统一金额与币种值对象（资金处理规则的唯一落地点）。
 *
 * <p><b>金额规则</b></p>
 * <ul>
 *   <li>一律使用 {@code long} 表达<b>最小货币单位</b>（人民币即为「分」），与库表
 *       {@code BIGINT} 列一一对应；禁止 double / float / BigDecimal 参与资金运算。</li>
 *   <li>余额类字段（available / frozen / total / total_income / total_expense）必须 {@code >= 0}，
 *       由库表 CHECK 与应用双重保证。</li>
 *   <li>发生额类字段（交易金额、冻结金额、调整金额）必须 {@code > 0}；方向由交易类型或
 *       调整方向表达，不靠正负号。</li>
 *   <li>流水增量（available_delta / frozen_delta / total_delta）允许正负，且
 *       {@code total_delta = available_delta + frozen_delta}。</li>
 *   <li>加减一律 {@link Math#addExact(long, long)} 语义，溢出直接抛错而非静默截断。</li>
 * </ul>
 *
 * <p><b>币种规则</b></p>
 * <ul>
 *   <li>ISO 4217 三位字母代码，统一大写（{@code CNY} / {@code USD}），落库 {@code CHAR(3)}。</li>
 *   <li>入参做去空格 + 转大写归一化；非三位字母一律拒绝（53015）。</li>
 *   <li>金额运算必须同币种，跨币种直接拒绝（53015），不做隐式汇率换算。</li>
 * </ul>
 */
public record Money(long amount, String currency) {

    /** ISO 4217 币种代码形如 CNY / USD */
    private static final Pattern CURRENCY_PATTERN = Pattern.compile("^[A-Z]{3}$");

    public Money {
        currency = normalizeCurrency(currency);
    }

    /**
     * 构造金额（允许正负：流水增量、余额调整等场景）。
     */
    public static Money of(long amount, String currency) {
        return new Money(amount, currency);
    }

    /**
     * 构造发生额（必须 &gt; 0：交易金额、冻结金额、调整金额）。
     */
    public static Money positive(long amount, String currency) {
        requirePositive(amount);
        return new Money(amount, currency);
    }

    /**
     * 零金额（同币种运算的加法单位元）。
     */
    public static Money zero(String currency) {
        return new Money(0L, currency);
    }

    public Money plus(Money other) {
        requireSameCurrency(this, other);
        return new Money(Math.addExact(amount, other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(this, other);
        return new Money(Math.subtractExact(amount, other.amount), currency);
    }

    public Money negate() {
        return new Money(Math.negateExact(amount), currency);
    }

    public boolean isZero() {
        return amount == 0L;
    }

    public boolean isPositive() {
        return amount > 0L;
    }

    public boolean isNegative() {
        return amount < 0L;
    }

    /**
     * 加法（long 直算版本，供 PO 映射/聚合使用）。
     */
    public static long addExact(long left, long right) {
        return Math.addExact(left, right);
    }

    /**
     * 减法（long 直算版本）：余额扣减前用其判断是否会为负。
     */
    public static long subtractExact(long left, long right) {
        return Math.subtractExact(left, right);
    }

    /**
     * 币种归一化：去空格 + 转大写 + ISO 4217 三位字母校验。
     */
    public static String normalizeCurrency(String currency) {
        if (currency == null) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_CURRENCY_INVALID,
                    Map.of("rule", "currency required"));
        }
        String normalized = currency.trim().toUpperCase(java.util.Locale.ROOT);
        if (!CURRENCY_PATTERN.matcher(normalized).matches()) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_CURRENCY_INVALID,
                    Map.of("currency", currency));
        }
        return normalized;
    }

    /**
     * 同币种校验（跨币种运算一律拒绝，不做隐式换算）。
     */
    public static void requireSameCurrency(Money left, Money right) {
        if (left == null || right == null) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_AMOUNT_INVALID,
                    Map.of("rule", "money required"));
        }
        if (!left.currency.equals(right.currency)) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_CURRENCY_INVALID,
                    Map.of("left", left.currency, "right", right.currency));
        }
    }

    /**
     * 发生额必须为正。
     */
    public static void requirePositive(long amount) {
        if (amount <= 0L) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_AMOUNT_INVALID,
                    Map.of("rule", "amount must be positive", "amount", String.valueOf(amount)));
        }
    }

    /**
     * 余额类金额必须非负。
     */
    public static void requireNonNegative(long amount) {
        if (amount < 0L) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_AMOUNT_INVALID,
                    Map.of("rule", "balance must not be negative", "amount", String.valueOf(amount)));
        }
    }
}
