package com.kemall.account.account.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.account.domain.model.AccountFreeze;
import com.kemall.account.account.domain.model.FreezeStatus;
import com.kemall.account.account.domain.repository.AccountFreezeRepository;
import com.kemall.account.account.infrastructure.persistence.entity.AccountFreezePO;
import com.kemall.account.account.infrastructure.persistence.mapper.AccountFreezeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 冻结记录仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class AccountFreezeRepositoryImpl implements AccountFreezeRepository {

    private final AccountFreezeMapper freezeMapper;

    @Override
    public void save(AccountFreeze freeze) {
        AccountFreezePO po = toPO(freeze);
        po.setId(freeze.getId() == null ? IdWorker.getId() : freeze.getId());
        freezeMapper.insert(po);
        freeze.setId(po.getId());
    }

    @Override
    public void update(AccountFreeze freeze) {
        freezeMapper.updateById(toPO(freeze));
    }

    @Override
    public Optional<AccountFreeze> findById(long tenantId, long shopId, long id) {
        return Optional.ofNullable(toDomain(freezeMapper.selectOne(
                new LambdaQueryWrapper<AccountFreezePO>()
                        .eq(AccountFreezePO::getTenantId, tenantId)
                        .eq(AccountFreezePO::getShopId, shopId)
                        .eq(AccountFreezePO::getId, id))));
    }

    @Override
    public Optional<AccountFreeze> findByIdForUpdate(long tenantId, long shopId, long id) {
        return Optional.ofNullable(toDomain(freezeMapper.findByIdForUpdate(tenantId, shopId, id)));
    }

    @Override
    public Optional<AccountFreeze> findByFreezeNo(long tenantId, String freezeNo) {
        return Optional.ofNullable(toDomain(freezeMapper.findByFreezeNo(tenantId, freezeNo)));
    }

    @Override
    public Optional<AccountFreeze> findByBusiness(long tenantId, long shopId, long accountId,
                                                  String businessType, String businessNo) {
        return Optional.ofNullable(toDomain(freezeMapper.findByBusiness(tenantId, shopId, accountId,
                businessType, businessNo)));
    }

    // ------------------------------------------------------------------
    // 映射
    // ------------------------------------------------------------------

    private AccountFreezePO toPO(AccountFreeze freeze) {
        AccountFreezePO po = new AccountFreezePO();
        po.setId(freeze.getId());
        po.setTenantId(freeze.getTenantId());
        po.setShopId(freeze.getShopId());
        po.setAccountId(freeze.getAccountId());
        po.setFreezeNo(freeze.getFreezeNo());
        po.setBusinessType(freeze.getBusinessType());
        po.setBusinessNo(freeze.getBusinessNo());
        po.setAmount(freeze.getAmount());
        po.setCurrency(freeze.getCurrency());
        po.setStatus(freeze.getStatus() == null ? null : freeze.getStatus().code());
        po.setFreezeTransactionId(freeze.getFreezeTransactionId());
        po.setCaptureTransactionId(freeze.getCaptureTransactionId());
        po.setReleaseTransactionId(freeze.getReleaseTransactionId());
        po.setExpiredAt(freeze.getExpiredAt());
        po.setCapturedAt(freeze.getCapturedAt());
        po.setReleasedAt(freeze.getReleasedAt());
        po.setCreatedAt(freeze.getCreatedAt());
        po.setUpdatedAt(freeze.getUpdatedAt());
        return po;
    }

    private AccountFreeze toDomain(AccountFreezePO po) {
        if (po == null) {
            return null;
        }
        return AccountFreeze.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .accountId(nz(po.getAccountId()))
                .freezeNo(po.getFreezeNo())
                .businessType(po.getBusinessType())
                .businessNo(po.getBusinessNo())
                .amount(nz(po.getAmount()))
                .currency(po.getCurrency())
                .status(FreezeStatus.fromCode(po.getStatus()))
                .freezeTransactionId(po.getFreezeTransactionId())
                .captureTransactionId(po.getCaptureTransactionId())
                .releaseTransactionId(po.getReleaseTransactionId())
                .expiredAt(po.getExpiredAt())
                .capturedAt(po.getCapturedAt())
                .releasedAt(po.getReleasedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
