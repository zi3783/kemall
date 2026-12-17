package com.kemall.pay.payment.infrastructure.persistence.repository;

import com.kemall.pay.payment.domain.model.IdempotencyRecord;
import com.kemall.pay.payment.domain.model.IdempotencyStatus;
import com.kemall.pay.payment.domain.repository.IdempotencyRepository;
import com.kemall.pay.payment.infrastructure.persistence.entity.IdempotencyRecordPO;
import com.kemall.pay.payment.infrastructure.persistence.mapper.IdempotencyRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 幂等记录仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class IdempotencyRepositoryImpl implements IdempotencyRepository {

    private final IdempotencyRecordMapper idempotencyMapper;

    @Override
    public boolean insertIfAbsent(IdempotencyRecord record) {
        try {
            idempotencyMapper.insert(toPO(record));
            return true;
        } catch (DuplicateKeyException e) {
            // 唯一键冲突：同身份已登记（对方事务提交后本行可被锁定读读到最终状态）
            return false;
        }
    }

    @Override
    public Optional<IdempotencyRecord> findForUpdate(long tenantId, String operation, String idempotencyKey) {
        return Optional.ofNullable(idempotencyMapper.selectForUpdate(tenantId, operation, idempotencyKey))
                .map(this::toDomain);
    }

    @Override
    public void update(IdempotencyRecord record) {
        IdempotencyRecordPO po = new IdempotencyRecordPO();
        po.setId(record.getId());
        po.setStatus(record.getStatus() == null ? null : record.getStatus().code());
        po.setResponseJson(record.getResponseJson());
        po.setResourceType(record.getResourceType());
        po.setResourceNo(record.getResourceNo());
        idempotencyMapper.updateById(po);
    }

    private IdempotencyRecordPO toPO(IdempotencyRecord record) {
        IdempotencyRecordPO po = new IdempotencyRecordPO();
        po.setId(record.getId());
        po.setTenantId(record.getTenantId());
        po.setOperation(record.getOperation());
        po.setIdempotencyKey(record.getIdempotencyKey());
        po.setRequestHash(record.getRequestHash());
        po.setResourceType(record.getResourceType());
        po.setResourceNo(record.getResourceNo());
        po.setStatus(record.getStatus() == null ? IdempotencyStatus.PROCESSING.code() : record.getStatus().code());
        po.setResponseJson(record.getResponseJson());
        po.setExpireAt(record.getExpireAt());
        return po;
    }

    private IdempotencyRecord toDomain(IdempotencyRecordPO po) {
        return IdempotencyRecord.restore(po.getId(), po.getTenantId(), po.getOperation(),
                po.getIdempotencyKey(), po.getRequestHash(), po.getResourceType(), po.getResourceNo(),
                po.getStatus(), po.getResponseJson());
    }
}
