package com.kemall.account.account.domain.repository;

import com.kemall.account.account.domain.model.AccountTransaction;
import com.kemall.account.account.domain.model.TransactionType;

import java.util.List;
import java.util.Optional;

/**
 * 资金交易仓储端口。
 */
public interface AccountTransactionRepository {

    void save(AccountTransaction transaction);

    Optional<AccountTransaction> findById(long tenantId, long shopId, long accountId, long id);

    Optional<AccountTransaction> findByTransactionNo(long tenantId, String transactionNo);

    /**
     * 按业务事件查（uk_business_event）：同一业务事件重复记账的幂等定位入口。
     */
    Optional<AccountTransaction> findByBusinessEvent(long tenantId, long shopId, long accountId,
                                                     String businessType, String businessEventNo,
                                                     TransactionType transactionType);

    /**
     * 账户流水（时间倒序，limit 上限由调用方控制，批量约定 ≤ 100）。
     */
    List<AccountTransaction> listByAccount(long tenantId, long shopId, long accountId, int limit);

    /**
     * 账户流水条数。
     */
    long countByAccount(long tenantId, long shopId, long accountId);

    /**
     * 账户流水分页（时间倒序）。
     */
    List<AccountTransaction> pageByAccount(long tenantId, long shopId, long accountId,
                                           int offset, int limit);

    /**
     * 按业务单号查流水（idx_business）。
     */
    List<AccountTransaction> listByBusinessNo(long tenantId, String businessType, String businessNo,
                                              int limit);
}
