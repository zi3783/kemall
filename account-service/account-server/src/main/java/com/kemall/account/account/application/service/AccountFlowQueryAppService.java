package com.kemall.account.account.application.service;

import com.kemall.account.account.controller.dto.AccountLedgerPageResp;
import com.kemall.account.account.controller.dto.AccountLedgerResp;
import com.kemall.account.account.controller.dto.AccountTransactionPageResp;
import com.kemall.account.account.controller.dto.AccountTransactionResp;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.AccountTransaction;
import com.kemall.account.account.domain.repository.AccountLedgerRepository;
import com.kemall.account.account.domain.repository.AccountTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 资金流水与账本查询应用服务。
 *
 * <p>流水按账户分页（发生时间倒序），支持按交易号精确定位与按业务单号（业务类型 +
 * 业务单号）反查；账本为只追加快照，按账户分页返回。所有入口先做账户作用域/归属校验：
 * 消费者越权一律 53011，店铺/平台按 tenantId + shopId 定位。</p>
 */
@Service
@RequiredArgsConstructor
public class AccountFlowQueryAppService {

    /** 默认页大小 */
    private static final int DEFAULT_SIZE = 20;

    /** 页大小上限 */
    private static final int MAX_SIZE = 100;

    private final AccountTransactionRepository transactionRepository;

    private final AccountLedgerRepository ledgerRepository;

    private final AccountQueryAppService accountQueryAppService;

    // ------------------------------------------------------------------
    // 流水
    // ------------------------------------------------------------------

    /**
     * 消费者账户流水（先校验账户归属当前用户）。
     */
    public AccountTransactionPageResp consumerTransactions(long tenantId, long accountId, long userId,
                                                          Integer page, Integer size) {
        accountQueryAppService.consumerDetail(tenantId, accountId, userId);
        return transactionPage(tenantId, 0L, accountId, page, size);
    }

    /**
     * 店铺账户流水（先校验账户属于当前店铺）。
     */
    public AccountTransactionPageResp shopTransactions(long tenantId, long shopId, long accountId,
                                                       Integer page, Integer size) {
        accountQueryAppService.shopDetail(tenantId, shopId, accountId);
        return transactionPage(tenantId, shopId, accountId, page, size);
    }

    /**
     * 平台视角账户流水（先校验账户存在）。
     */
    public AccountTransactionPageResp platformTransactions(long tenantId, long shopId, long accountId,
                                                           Integer page, Integer size) {
        accountQueryAppService.platformDetail(tenantId, shopId, accountId);
        return transactionPage(tenantId, shopId, accountId, page, size);
    }

    /**
     * 按交易号查流水（店铺内定位；跨店铺不可见）。
     */
    public AccountTransactionResp byTransactionNo(long tenantId, long shopId, String transactionNo) {
        AccountTransaction transaction = transactionRepository
                .findByTransactionNo(tenantId, transactionNo)
                .filter(item -> item.getShopId() == shopId)
                .orElseThrow(() -> notFound(Map.of("transactionNo", String.valueOf(transactionNo))));
        return AccountTransactionResp.from(transaction);
    }

    /**
     * 按业务单号反查流水（idx_business，时间倒序，最多 100 条）。
     *
     * @param shopId 为空时跨店铺（仅平台视角使用）
     */
    public List<AccountTransactionResp> byBusinessNo(long tenantId, Long shopId, String businessType,
                                                     String businessNo) {
        return transactionRepository.listByBusinessNo(tenantId, businessType, businessNo, MAX_SIZE)
                .stream()
                .filter(item -> shopId == null || item.getShopId() == shopId)
                .map(AccountTransactionResp::from)
                .toList();
    }

    // ------------------------------------------------------------------
    // 账本
    // ------------------------------------------------------------------

    /**
     * 店铺账户账本分页。
     */
    public AccountLedgerPageResp shopLedger(long tenantId, long shopId, long accountId,
                                            Integer page, Integer size) {
        accountQueryAppService.shopDetail(tenantId, shopId, accountId);
        return ledgerPage(tenantId, shopId, accountId, page, size);
    }

    /**
     * 平台视角账户账本分页。
     */
    public AccountLedgerPageResp platformLedger(long tenantId, long shopId, long accountId,
                                                Integer page, Integer size) {
        accountQueryAppService.platformDetail(tenantId, shopId, accountId);
        return ledgerPage(tenantId, shopId, accountId, page, size);
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private AccountTransactionPageResp transactionPage(long tenantId, long shopId, long accountId,
                                                       Integer page, Integer size) {
        int pageNo = pageNo(page);
        int pageSize = pageSize(size);
        long total = transactionRepository.countByAccount(tenantId, shopId, accountId);
        if (total == 0) {
            return new AccountTransactionPageResp(0L, pageNo, pageSize, List.of());
        }
        List<AccountTransactionResp> items = transactionRepository
                .pageByAccount(tenantId, shopId, accountId, (pageNo - 1) * pageSize, pageSize).stream()
                .map(AccountTransactionResp::from)
                .toList();
        return new AccountTransactionPageResp(total, pageNo, pageSize, items);
    }

    private AccountLedgerPageResp ledgerPage(long tenantId, long shopId, long accountId,
                                             Integer page, Integer size) {
        int pageNo = pageNo(page);
        int pageSize = pageSize(size);
        long total = ledgerRepository.countByAccount(tenantId, shopId, accountId);
        if (total == 0) {
            return new AccountLedgerPageResp(0L, pageNo, pageSize, List.of());
        }
        List<AccountLedgerResp> items = ledgerRepository
                .pageByAccount(tenantId, shopId, accountId, (pageNo - 1) * pageSize, pageSize).stream()
                .map(AccountLedgerResp::from)
                .toList();
        return new AccountLedgerPageResp(total, pageNo, pageSize, items);
    }

    private int pageNo(Integer page) {
        return page == null || page < 1 ? 1 : page;
    }

    private int pageSize(Integer size) {
        return size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
    }

    private AccountBusinessException notFound(Map<String, Object> context) {
        return new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND, context);
    }
}
