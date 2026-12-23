package com.kemall.account.account.domain.repository;

import com.kemall.account.account.domain.model.AccountOperation;
import com.kemall.account.account.domain.model.TransactionType;

import java.time.LocalDateTime;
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

    /**
     * 按幂等键查最近一条操作（不含命令类型，结果查询接口用）。
     */
    Optional<AccountOperation> findLatestByKey(long tenantId, long shopId, long accountId,
                                               String idempotencyKey);

    /**
     * 接管超时未完成的处理中记录（刷新 created_at 作为接管租约）。
     */
    boolean tryTakeover(long id, LocalDateTime staleBefore, LocalDateTime now);

    /**
     * 接管明确失败记录以同键重试。
     */
    boolean tryResumeFailed(long id, LocalDateTime now);

    /**
     * 写入成功结论与重放快照（随调用方事务提交）。
     */
    void markSuccess(long id, Long transactionId, String resultCode, String resultMessage,
                     String resultPayload, LocalDateTime completedAt);

    /**
     * 写入失败结论（仅处理中→失败，返回是否生效）。
     */
    boolean markFailedIfProcessing(long id, String resultCode, String resultMessage,
                                   LocalDateTime completedAt);
}
