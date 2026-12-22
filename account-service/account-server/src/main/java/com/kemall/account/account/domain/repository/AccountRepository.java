package com.kemall.account.account.domain.repository;

import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountType;

import java.util.Optional;

/**
 * 账户仓储端口。
 *
 * <p>资金变动一律先 {@link #findByIdForUpdate} 行锁账户再改写余额：可用余额不足、
 * 冻结/解冻金额越界等判断都必须在同一行锁内完成，避免并发透支。
 * 更新走乐观锁（version），冲突抛 53019。</p>
 */
public interface AccountRepository {

    void save(Account account);

    /**
     * 按版本更新（version + 1）。
     */
    void update(Account account);

    Optional<Account> findById(long tenantId, long shopId, long id);

    /**
     * 账户行锁（资金变动固定入口）。
     */
    Optional<Account> findByIdForUpdate(long tenantId, long shopId, long id);

    Optional<Account> findByAccountNo(long tenantId, String accountNo);

    /**
     * 按归属维度查找（uk_account_owner）：开户幂等的定位入口。
     */
    Optional<Account> findByOwner(long tenantId, long shopId, AccountOwnerType ownerType,
                                  long ownerId, AccountType accountType, String currency);
}
