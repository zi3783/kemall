package com.kemall.account.account.domain.repository;

import com.kemall.account.account.domain.model.AccountFreeze;

import java.util.Optional;

/**
 * 冻结记录仓储端口。
 *
 * <p>核销/解冻必须先 {@link #findByIdForUpdate} 行锁冻结记录：仅有冻结中记录可继续，
 * 终态不可复用（V1 全额口径）。</p>
 */
public interface AccountFreezeRepository {

    void save(AccountFreeze freeze);

    void update(AccountFreeze freeze);

    Optional<AccountFreeze> findById(long tenantId, long shopId, long id);

    /**
     * 冻结记录行锁（核销/解冻固定入口）。
     */
    Optional<AccountFreeze> findByIdForUpdate(long tenantId, long shopId, long id);

    Optional<AccountFreeze> findByFreezeNo(long tenantId, String freezeNo);

    /**
     * 按业务单查（uk_business_freeze）：冻结幂等定位入口。
     */
    Optional<AccountFreeze> findByBusiness(long tenantId, long shopId, long accountId,
                                           String businessType, String businessNo);
}
