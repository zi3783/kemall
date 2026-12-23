package com.kemall.account.account.application.support;

import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountStatus;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 账户事件载荷构造（ACCOUNT_OPENED / ACCOUNT_STATUS_CHANGED）。
 *
 * <p>载荷为下游可直接消费的快照：账户标识、归属、状态与余额；事件排序依赖
 * outbox_message.aggregate_version（= 账户 version），载荷内再冗余一份便于消费端校验。</p>
 */
public final class AccountEventPayloads {

    private AccountEventPayloads() {
    }

    /**
     * 账户已开户。
     */
    public static Map<String, Object> opened(Account account) {
        Map<String, Object> payload = base(account);
        payload.put("openedAt", account.getOpenedAt());
        return payload;
    }

    /**
     * 账户状态变更。
     */
    public static Map<String, Object> statusChanged(Account account, AccountStatus fromStatus,
                                                    Long operatorId, LocalDateTime occurredAt) {
        Map<String, Object> payload = base(account);
        payload.put("fromStatus", fromStatus == null ? null : fromStatus.code());
        payload.put("toStatus", account.getStatus().code());
        payload.put("operatorId", operatorId);
        payload.put("occurredAt", occurredAt);
        return payload;
    }

    /**
     * 账户余额变更（交易完成后调用：账户余额快照取变动后值）。
     */
    public static Map<String, Object> balanceChanged(Account accountAfter,
                                                     com.kemall.account.account.domain.model.AccountTransaction transaction,
                                                     long availableDelta, long frozenDelta, long totalDelta) {
        Map<String, Object> payload = base(accountAfter);
        payload.put("transactionId", transaction.getId());
        payload.put("transactionNo", transaction.getTransactionNo());
        payload.put("transactionType", transaction.getTransactionType().code());
        payload.put("amount", transaction.getAmount());
        payload.put("businessType", transaction.getBusinessType());
        payload.put("businessNo", transaction.getBusinessNo());
        payload.put("businessEventNo", transaction.getBusinessEventNo());
        payload.put("availableDelta", availableDelta);
        payload.put("frozenDelta", frozenDelta);
        payload.put("totalDelta", totalDelta);
        payload.put("occurredAt", transaction.getOccurredAt());
        return payload;
    }

    private static Map<String, Object> base(Account account) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("accountId", account.getId());
        payload.put("accountNo", account.getAccountNo());
        payload.put("tenantId", account.getTenantId());
        payload.put("shopId", account.getShopId());
        payload.put("ownerType", account.getOwnerType().code());
        payload.put("ownerId", account.getOwnerId());
        payload.put("accountType", account.getAccountType().code());
        payload.put("currency", account.getCurrency());
        payload.put("status", account.getStatus().code());
        payload.put("availableBalance", account.getAvailableBalance());
        payload.put("frozenBalance", account.getFrozenBalance());
        payload.put("totalBalance", account.getTotalBalance());
        payload.put("version", account.getVersion());
        return payload;
    }
}
