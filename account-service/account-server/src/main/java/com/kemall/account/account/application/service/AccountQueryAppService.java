package com.kemall.account.account.application.service;

import com.kemall.account.account.application.support.AccountOwnershipGuard;
import com.kemall.account.account.controller.dto.AccountPageResp;
import com.kemall.account.account.controller.dto.AccountResp;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountStatus;
import com.kemall.account.account.domain.model.AccountType;
import com.kemall.account.account.domain.repository.AccountQuery;
import com.kemall.account.account.domain.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 账户查询应用服务（消费者 / 店铺 / 租户 / 平台共用）。
 *
 * <p>作用域隔离：消费者固定 tenantId + shopId=0 + ownerType=USER + ownerId=当前用户
 * （详情校验归属，越权一律按「不存在」处理，避免枚举）；店铺固定 tenantId + shopId；
 * 租户固定 tenantId + shopId=0；平台可按租户/店铺筛选，也可跨租户。</p>
 */
@Service
@RequiredArgsConstructor
public class AccountQueryAppService {

    /** 默认页大小 */
    private static final int DEFAULT_SIZE = 20;

    /** 页大小上限 */
    private static final int MAX_SIZE = 100;

    private final AccountRepository accountRepository;

    // ------------------------------------------------------------------
    // 消费者
    // ------------------------------------------------------------------

    public AccountResp consumerDetail(long tenantId, long accountId, long userId) {
        Account account = findOrThrow(tenantId, 0L, accountId);
        AccountOwnershipGuard.requireConsumerOwned(account, userId);
        return AccountResp.from(account);
    }

    public AccountPageResp consumerPage(long tenantId, long userId, Integer accountType,
                                       Integer status, Integer page, Integer size) {
        AccountQuery query = new AccountQuery(tenantId, 0L, userId, AccountOwnerType.USER,
                accountType == null ? null : AccountType.fromCode(accountType),
                status == null ? null : AccountStatus.fromCode(status));
        return pageOf(query, page, size);
    }

    // ------------------------------------------------------------------
    // 店铺
    // ------------------------------------------------------------------

    public AccountResp shopDetail(long tenantId, long shopId, long accountId) {
        return AccountResp.from(findOrThrow(tenantId, shopId, accountId));
    }

    public AccountResp shopDetailByNo(long tenantId, long shopId, String accountNo) {
        Account account = accountRepository.findByAccountNo(tenantId, accountNo)
                .filter(item -> item.getShopId() == shopId)
                .orElseThrow(() -> notFound(null));
        return AccountResp.from(account);
    }

    public AccountPageResp shopPage(long tenantId, long shopId, Long ownerId, Integer ownerType,
                                    Integer accountType, Integer status, Integer page, Integer size) {
        AccountQuery query = new AccountQuery(tenantId, shopId, ownerId,
                ownerType == null ? null : AccountOwnerType.fromCode(ownerType),
                accountType == null ? null : AccountType.fromCode(accountType),
                status == null ? null : AccountStatus.fromCode(status));
        return pageOf(query, page, size);
    }

    // ------------------------------------------------------------------
    // 租户（租户维度账户固定 shopId=0）
    // ------------------------------------------------------------------

    public AccountResp tenantDetail(long tenantId, long accountId) {
        return AccountResp.from(findOrThrow(tenantId, 0L, accountId));
    }

    public AccountPageResp tenantPage(long tenantId, Integer ownerType, Integer accountType,
                                      Integer status, Integer page, Integer size) {
        AccountQuery query = new AccountQuery(tenantId, 0L, null,
                ownerType == null ? null : AccountOwnerType.fromCode(ownerType),
                accountType == null ? null : AccountType.fromCode(accountType),
                status == null ? null : AccountStatus.fromCode(status));
        return pageOf(query, page, size);
    }

    // ------------------------------------------------------------------
    // 平台
    // ------------------------------------------------------------------

    public AccountResp platformDetail(long tenantId, long shopId, long accountId) {
        return AccountResp.from(findOrThrow(tenantId, shopId, accountId));
    }

    public AccountPageResp platformPage(Long tenantId, Long shopId, Long ownerId, Integer ownerType,
                                        Integer accountType, Integer status, Integer page, Integer size) {
        AccountQuery query = new AccountQuery(tenantId, shopId, ownerId,
                ownerType == null ? null : AccountOwnerType.fromCode(ownerType),
                accountType == null ? null : AccountType.fromCode(accountType),
                status == null ? null : AccountStatus.fromCode(status));
        return pageOf(query, page, size);
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private Account findOrThrow(long tenantId, long shopId, long accountId) {
        return accountRepository.findById(tenantId, shopId, accountId)
                .orElseThrow(() -> notFound(accountId));
    }

    private AccountPageResp pageOf(AccountQuery query, Integer page, Integer size) {
        int pageNo = page == null || page < 1 ? 1 : page;
        int pageSize = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        long total = accountRepository.count(query);
        if (total == 0) {
            return new AccountPageResp(0L, pageNo, pageSize, List.of());
        }
        List<AccountResp> items = accountRepository
                .page(query, (pageNo - 1) * pageSize, pageSize).stream()
                .map(AccountResp::from)
                .toList();
        return new AccountPageResp(total, pageNo, pageSize, items);
    }

    private AccountBusinessException notFound(Long accountId) {
        return new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                Map.of("accountId", accountId == null ? "" : String.valueOf(accountId)));
    }
}
