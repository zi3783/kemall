package com.kemall.pay.payment.domain.repository;

import com.kemall.pay.payment.domain.model.IdempotencyRecord;

import java.util.Optional;

/**
 * 幂等记录仓储端口。
 */
public interface IdempotencyRepository {

    /**
     * 插入幂等记录（唯一键冲突时返回 false，不抛异常）：
     * 冲突本身即为「同身份已有请求」的判定依据，且唯一索引会阻塞到对方事务提交，
     * 因此后到者随后能读到最终状态。
     */
    boolean insertIfAbsent(IdempotencyRecord record);

    /**
     * 锁定读（FOR UPDATE）：读取最新已提交状态（不受可重复读快照影响）。
     */
    Optional<IdempotencyRecord> findForUpdate(long tenantId, String operation, String idempotencyKey);

    void update(IdempotencyRecord record);
}
