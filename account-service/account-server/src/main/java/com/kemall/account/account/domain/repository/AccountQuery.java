package com.kemall.account.account.domain.repository;

import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountStatus;
import com.kemall.account.account.domain.model.AccountType;

/**
 * 账户分页查询条件。
 *
 * <p>字段为空表示不限制：平台端可跨租户（tenantId 为空）；店铺端固定 tenantId + shopId；
 * 消费者端固定 ownerType=USER + ownerId。</p>
 */
public record AccountQuery(
        Long tenantId,
        Long shopId,
        Long ownerId,
        AccountOwnerType ownerType,
        AccountType accountType,
        AccountStatus status
) {
}
