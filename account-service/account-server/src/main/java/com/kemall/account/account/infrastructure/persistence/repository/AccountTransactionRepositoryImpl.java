package com.kemall.account.account.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.account.domain.model.AccountTransaction;
import com.kemall.account.account.domain.model.TransactionStatus;
import com.kemall.account.account.domain.model.TransactionType;
import com.kemall.account.account.domain.repository.AccountTransactionRepository;
import com.kemall.account.account.infrastructure.persistence.entity.AccountTransactionPO;
import com.kemall.account.account.infrastructure.persistence.mapper.AccountTransactionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 资金交易仓储实现（交易为追加型记录，无更新方法）。
 */
@Repository
@RequiredArgsConstructor
public class AccountTransactionRepositoryImpl implements AccountTransactionRepository {

    private final AccountTransactionMapper transactionMapper;

    @Override
    public void save(AccountTransaction transaction) {
        AccountTransactionPO po = toPO(transaction);
        po.setId(transaction.getId() == null ? IdWorker.getId() : transaction.getId());
        transactionMapper.insert(po);
        transaction.setId(po.getId());
    }

    @Override
    public Optional<AccountTransaction> findById(long tenantId, long shopId, long accountId, long id) {
        return Optional.ofNullable(toDomain(transactionMapper.selectOne(
                new LambdaQueryWrapper<AccountTransactionPO>()
                        .eq(AccountTransactionPO::getTenantId, tenantId)
                        .eq(AccountTransactionPO::getShopId, shopId)
                        .eq(AccountTransactionPO::getAccountId, accountId)
                        .eq(AccountTransactionPO::getId, id))));
    }

    @Override
    public Optional<AccountTransaction> findByTransactionNo(long tenantId, String transactionNo) {
        return Optional.ofNullable(toDomain(
                transactionMapper.findByTransactionNo(tenantId, transactionNo)));
    }

    @Override
    public Optional<AccountTransaction> findByBusinessEvent(long tenantId, long shopId, long accountId,
                                                            String businessType, String businessEventNo,
                                                            TransactionType transactionType) {
        return Optional.ofNullable(toDomain(transactionMapper.findByBusinessEvent(tenantId, shopId,
                accountId, businessType, businessEventNo, transactionType.code())));
    }

    @Override
    public List<AccountTransaction> listByAccount(long tenantId, long shopId, long accountId, int limit) {
        return transactionMapper.listByAccount(tenantId, shopId, accountId, limit).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countByAccount(long tenantId, long shopId, long accountId) {
        return transactionMapper.countByAccount(tenantId, shopId, accountId);
    }

    @Override
    public List<AccountTransaction> pageByAccount(long tenantId, long shopId, long accountId,
                                                  int offset, int limit) {
        return transactionMapper.pageByAccount(tenantId, shopId, accountId, offset, limit).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<AccountTransaction> listByBusinessNo(long tenantId, String businessType,
                                                     String businessNo, int limit) {
        return transactionMapper.listByBusinessNo(tenantId, businessType, businessNo, limit).stream()
                .map(this::toDomain)
                .toList();
    }

    // ------------------------------------------------------------------
    // 映射
    // ------------------------------------------------------------------

    private AccountTransactionPO toPO(AccountTransaction transaction) {
        AccountTransactionPO po = new AccountTransactionPO();
        po.setId(transaction.getId());
        po.setTenantId(transaction.getTenantId());
        po.setShopId(transaction.getShopId());
        po.setAccountId(transaction.getAccountId());
        po.setTransactionNo(transaction.getTransactionNo());
        po.setTransactionType(transaction.getTransactionType() == null
                ? null : transaction.getTransactionType().code());
        po.setAmount(transaction.getAmount());
        po.setCurrency(transaction.getCurrency());
        po.setBusinessType(transaction.getBusinessType());
        po.setBusinessNo(transaction.getBusinessNo());
        po.setBusinessEventNo(transaction.getBusinessEventNo());
        po.setBusinessRefId(transaction.getBusinessRefId());
        po.setRelatedTransactionId(transaction.getRelatedTransactionId());
        po.setStatus(transaction.getStatus() == null ? null : transaction.getStatus().code());
        po.setRemark(transaction.getRemark());
        po.setOccurredAt(transaction.getOccurredAt());
        po.setCreatedAt(transaction.getCreatedAt());
        return po;
    }

    private AccountTransaction toDomain(AccountTransactionPO po) {
        if (po == null) {
            return null;
        }
        return AccountTransaction.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .accountId(nz(po.getAccountId()))
                .transactionNo(po.getTransactionNo())
                .transactionType(TransactionType.fromCode(po.getTransactionType()))
                .amount(nz(po.getAmount()))
                .currency(po.getCurrency())
                .businessType(po.getBusinessType())
                .businessNo(po.getBusinessNo())
                .businessEventNo(po.getBusinessEventNo())
                .businessRefId(po.getBusinessRefId())
                .relatedTransactionId(po.getRelatedTransactionId())
                .status(TransactionStatus.fromCode(po.getStatus()))
                .remark(po.getRemark())
                .occurredAt(po.getOccurredAt())
                .createdAt(po.getCreatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
