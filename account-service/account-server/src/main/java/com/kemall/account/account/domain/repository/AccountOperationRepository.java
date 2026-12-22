package com.kemall.account.account.domain.repository;

import com.kemall.account.account.domain.model.AccountOperation;
import com.kemall.account.account.domain.model.TransactionType;

import java.util.Optional;

/**
 * 资金命令幂等记录仓储端口。
 *
 * <p>幂等作用域与唯一键一致：（tenant, shop, account, operation_type, idempotency_key）。</p>
 */
public interface AccountOperationRepository {

    void save(AccountOperation operation);

    void update(AccountOperation operation);

    Optional<AccountOperation> findById(long id);

    /**
     * 按幂等键查询（同键裁决：重放 / 接管 / 冲突）。
     */
    Optional<AccountOperation> findByIdempotencyKey(long tenantId, long shopId, long accountId,
                                                    TransactionType operationType,
                                                    String idempotencyKey);
}
