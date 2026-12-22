package com.kemall.account.account.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.account.domain.model.AccountLedger;
import com.kemall.account.account.domain.model.TransactionType;
import com.kemall.account.account.domain.repository.AccountLedgerRepository;
import com.kemall.account.account.infrastructure.persistence.entity.AccountLedgerPO;
import com.kemall.account.account.infrastructure.persistence.mapper.AccountLedgerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 不可变账本仓储实现（只追加，无更新/删除）。
 */
@Repository
@RequiredArgsConstructor
public class AccountLedgerRepositoryImpl implements AccountLedgerRepository {

    private final AccountLedgerMapper ledgerMapper;

    @Override
    public void saveBatch(List<AccountLedger> ledgers) {
        for (AccountLedger ledger : ledgers) {
            // 落库前校验账本不变式（总额增量守恒、余额非负）
            ledger.assertInvariant();
            AccountLedgerPO po = toPO(ledger);
            po.setId(ledger.getId() == null ? IdWorker.getId() : ledger.getId());
            ledgerMapper.insert(po);
            ledger.setId(po.getId());
        }
    }

    @Override
    public List<AccountLedger> listByTransaction(long tenantId, long shopId, long accountId,
                                                 long transactionId) {
        return ledgerMapper.listByTransaction(tenantId, shopId, accountId, transactionId).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<AccountLedger> listByAccount(long tenantId, long shopId, long accountId, int limit) {
        return ledgerMapper.listByAccount(tenantId, shopId, accountId, limit).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countByAccount(long tenantId, long shopId, long accountId) {
        return ledgerMapper.countByAccount(tenantId, shopId, accountId);
    }

    @Override
    public List<AccountLedger> pageByAccount(long tenantId, long shopId, long accountId,
                                             int offset, int limit) {
        return ledgerMapper.pageByAccount(tenantId, shopId, accountId, offset, limit).stream()
                .map(this::toDomain)
                .toList();
    }

    // ------------------------------------------------------------------
    // 映射
    // ------------------------------------------------------------------

    private AccountLedgerPO toPO(AccountLedger ledger) {
        AccountLedgerPO po = new AccountLedgerPO();
        po.setId(ledger.getId());
        po.setTenantId(ledger.getTenantId());
        po.setShopId(ledger.getShopId());
        po.setAccountId(ledger.getAccountId());
        po.setTransactionId(ledger.getTransactionId());
        po.setTransactionNo(ledger.getTransactionNo());
        po.setSequenceNo(ledger.getSequenceNo());
        po.setTransactionType(ledger.getTransactionType() == null
                ? null : ledger.getTransactionType().code());
        po.setAvailableDelta(ledger.getAvailableDelta());
        po.setFrozenDelta(ledger.getFrozenDelta());
        po.setTotalDelta(ledger.getTotalDelta());
        po.setAvailableBalance(ledger.getAvailableBalance());
        po.setFrozenBalance(ledger.getFrozenBalance());
        po.setTotalBalance(ledger.getTotalBalance());
        po.setCurrency(ledger.getCurrency());
        po.setBusinessType(ledger.getBusinessType());
        po.setBusinessNo(ledger.getBusinessNo());
        po.setRemark(ledger.getRemark());
        po.setCreatedAt(ledger.getCreatedAt());
        return po;
    }

    private AccountLedger toDomain(AccountLedgerPO po) {
        if (po == null) {
            return null;
        }
        return AccountLedger.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .accountId(nz(po.getAccountId()))
                .transactionId(nz(po.getTransactionId()))
                .transactionNo(po.getTransactionNo())
                .sequenceNo(po.getSequenceNo() == null ? 1 : po.getSequenceNo())
                .transactionType(TransactionType.fromCode(po.getTransactionType()))
                .availableDelta(nz(po.getAvailableDelta()))
                .frozenDelta(nz(po.getFrozenDelta()))
                .totalDelta(nz(po.getTotalDelta()))
                .availableBalance(nz(po.getAvailableBalance()))
                .frozenBalance(nz(po.getFrozenBalance()))
                .totalBalance(nz(po.getTotalBalance()))
                .currency(po.getCurrency())
                .businessType(po.getBusinessType())
                .businessNo(po.getBusinessNo())
                .remark(po.getRemark())
                .createdAt(po.getCreatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
