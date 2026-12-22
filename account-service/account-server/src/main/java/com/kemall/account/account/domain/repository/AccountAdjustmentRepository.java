package com.kemall.account.account.domain.repository;

import com.kemall.account.account.domain.model.AccountAdjustment;
import com.kemall.account.account.domain.model.AdjustmentStatus;

import java.util.List;
import java.util.Optional;

/**
 * 手工调整单仓储端口。
 */
public interface AccountAdjustmentRepository {

    void save(AccountAdjustment adjustment);

    void update(AccountAdjustment adjustment);

    Optional<AccountAdjustment> findById(long tenantId, long shopId, long id);

    /**
     * 调整单行锁（审批/执行固定入口，防重复执行）。
     */
    Optional<AccountAdjustment> findByIdForUpdate(long tenantId, long shopId, long id);

    Optional<AccountAdjustment> findByAdjustmentNo(long tenantId, String adjustmentNo);

    /**
     * 账户调整单列表（时间倒序；status 可空）。
     */
    List<AccountAdjustment> listByAccount(long tenantId, long shopId, long accountId,
                                          AdjustmentStatus status, int limit);
}
