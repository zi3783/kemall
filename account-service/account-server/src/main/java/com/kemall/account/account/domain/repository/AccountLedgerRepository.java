package com.kemall.account.account.domain.repository;

import com.kemall.account.account.domain.model.AccountLedger;

import java.util.List;

/**
 * 不可变账本仓储端口（只追加，无更新/删除）。
 */
public interface AccountLedgerRepository {

    /**
     * 批量追加（单批 ≤ 100，按主键升序写入）。
     */
    void saveBatch(List<AccountLedger> ledgers);

    /**
     * 单笔交易的账本明细（sequence_no 升序）。
     */
    List<AccountLedger> listByTransaction(long tenantId, long shopId, long accountId, long transactionId);

    /**
     * 账户账本（时间倒序，limit 上限由调用方控制）。
     */
    List<AccountLedger> listByAccount(long tenantId, long shopId, long accountId, int limit);

    /**
     * 账户账本条数。
     */
    long countByAccount(long tenantId, long shopId, long accountId);

    /**
     * 账户账本分页（时间倒序）。
     */
    List<AccountLedger> pageByAccount(long tenantId, long shopId, long accountId,
                                      int offset, int limit);
}
