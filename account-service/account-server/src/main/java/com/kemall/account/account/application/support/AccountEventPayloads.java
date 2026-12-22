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
