package com.kemall.account.account.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountStatus;
import com.kemall.account.account.domain.model.AccountType;
import com.kemall.account.account.domain.model.Money;
import com.kemall.account.account.domain.repository.AccountQuery;
import com.kemall.account.account.domain.repository.AccountRepository;
import com.kemall.account.account.domain.repository.BalanceChangeCommand;
import com.kemall.account.account.infrastructure.persistence.entity.AccountPO;
import com.kemall.account.account.infrastructure.persistence.mapper.AccountMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 账户仓储实现。
 *
 * <p>更新走 MyBatis-Plus 乐观锁（PO.version 标注 @Version）：affected = 0 视为版本冲突（53019）。</p>
 */
@Repository
@RequiredArgsConstructor
public class AccountRepositoryImpl implements AccountRepository {

    private final AccountMapper accountMapper;

    @Override
    public void save(Account account) {
        account.assertBalanceInvariant();
        AccountPO po = toPO(account);
        po.setId(account.getId() == null ? IdWorker.getId() : account.getId());
        po.setVersion(account.getVersion());
        accountMapper.insert(po);
        account.setId(po.getId());
    }

    @Override
    public void update(Account account) {
        account.assertBalanceInvariant();
        AccountPO po = toPO(account);
        int affected = accountMapper.updateById(po);
        if (affected == 0) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_VERSION_CONFLICT,
                    Map.of("accountId", String.valueOf(account.getId()),
                            "version", String.valueOf(account.getVersion())));
        }
        // 回填乐观锁递增后的版本与更新时间（Outbox aggregate_version 取此值）
        account.setVersion(po.getVersion() == null ? account.getVersion() + 1 : po.getVersion());
        account.setUpdatedAt(po.getUpdatedAt() == null ? LocalDateTime.now() : po.getUpdatedAt());
    }

    @Override
    public Optional<Account> findById(long tenantId, long shopId, long id) {
        return Optional.ofNullable(toDomain(accountMapper.selectOne(new LambdaQueryWrapper<AccountPO>()
                .eq(AccountPO::getTenantId, tenantId)
                .eq(AccountPO::getShopId, shopId)
                .eq(AccountPO::getId, id))));
    }

    @Override
    public Optional<Account> findByIdForUpdate(long tenantId, long shopId, long id) {
        return Optional.ofNullable(toDomain(accountMapper.findByIdForUpdate(tenantId, shopId, id)));
    }

    @Override
    public Optional<Account> findByAccountNo(long tenantId, String accountNo) {
        return Optional.ofNullable(toDomain(accountMapper.findByAccountNo(tenantId, accountNo)));
    }

    @Override
    public Optional<Account> findByOwner(long tenantId, long shopId, AccountOwnerType ownerType,
                                         long ownerId, AccountType accountType, String currency) {
        String normalized = Money.normalizeCurrency(currency);
        return Optional.ofNullable(toDomain(accountMapper.selectOne(new LambdaQueryWrapper<AccountPO>()
                .eq(AccountPO::getTenantId, tenantId)
                .eq(AccountPO::getShopId, shopId)
                .eq(AccountPO::getOwnerType, ownerType.code())
                .eq(AccountPO::getOwnerId, ownerId)
                .eq(AccountPO::getAccountType, accountType.code())
                .eq(AccountPO::getCurrency, normalized))));
    }

    @Override
    public List<Account> page(AccountQuery query, int offset, int limit) {
        return accountMapper.selectList(wrapperOf(query)
                        .orderByDesc(AccountPO::getCreatedAt)
                        .orderByDesc(AccountPO::getId)
                        .last("LIMIT " + Math.max(offset, 0) + ", " + Math.max(limit, 1)))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long count(AccountQuery query) {
        Long total = accountMapper.selectCount(wrapperOf(query));
        return total == null ? 0L : total;
    }

    @Override
    public boolean applyBalanceChange(BalanceChangeCommand command) {
        return switch (command.op()) {
            case CREDIT -> accountMapper.creditBalance(command.tenantId(), command.shopId(),
                    command.accountId(), command.amount(), command.expectedVersion(), command.now()) > 0;
            case DEBIT -> accountMapper.debitBalance(command.tenantId(), command.shopId(),
                    command.accountId(), command.amount(), command.expectedVersion(), command.now()) > 0;
            case FREEZE -> accountMapper.freezeBalance(command.tenantId(), command.shopId(),
                    command.accountId(), command.amount(), command.expectedVersion(), command.now()) > 0;
            case CAPTURE -> accountMapper.captureFrozenBalance(command.tenantId(), command.shopId(),
                    command.accountId(), command.amount(), command.expectedVersion(), command.now()) > 0;
            case RELEASE -> accountMapper.releaseFrozenBalance(command.tenantId(), command.shopId(),
                    command.accountId(), command.amount(), command.expectedVersion(), command.now()) > 0;
        };
    }

    private LambdaQueryWrapper<AccountPO> wrapperOf(AccountQuery query) {
        LambdaQueryWrapper<AccountPO> wrapper = new LambdaQueryWrapper<>();
        if (query == null) {
            return wrapper;
        }
        if (query.tenantId() != null) {
            wrapper.eq(AccountPO::getTenantId, query.tenantId());
        }
        if (query.shopId() != null) {
            wrapper.eq(AccountPO::getShopId, query.shopId());
        }
        if (query.ownerType() != null) {
            wrapper.eq(AccountPO::getOwnerType, query.ownerType().code());
        }
        if (query.ownerId() != null) {
            wrapper.eq(AccountPO::getOwnerId, query.ownerId());
        }
        if (query.accountType() != null) {
            wrapper.eq(AccountPO::getAccountType, query.accountType().code());
        }
        if (query.status() != null) {
            wrapper.eq(AccountPO::getStatus, query.status().code());
        }
        return wrapper;
    }

    // ------------------------------------------------------------------
    // 映射
    // ------------------------------------------------------------------

    private AccountPO toPO(Account account) {
        AccountPO po = new AccountPO();
        po.setId(account.getId());
        po.setTenantId(account.getTenantId());
        po.setShopId(account.getShopId());
        po.setAccountNo(account.getAccountNo());
        po.setOwnerType(account.getOwnerType() == null ? null : account.getOwnerType().code());
        po.setOwnerId(account.getOwnerId());
        po.setAccountType(account.getAccountType() == null ? null : account.getAccountType().code());
        po.setCurrency(account.getCurrency());
        po.setStatus(account.getStatus() == null ? null : account.getStatus().code());
        po.setAvailableBalance(account.getAvailableBalance());
        po.setFrozenBalance(account.getFrozenBalance());
        po.setTotalBalance(account.getTotalBalance());
        po.setTotalIncome(account.getTotalIncome());
        po.setTotalExpense(account.getTotalExpense());
        po.setVersion(account.getVersion());
        po.setOpenedAt(account.getOpenedAt());
        po.setClosedAt(account.getClosedAt());
        po.setCreatedAt(account.getCreatedAt());
        po.setUpdatedAt(account.getUpdatedAt());
        return po;
    }

    private Account toDomain(AccountPO po) {
        if (po == null) {
            return null;
        }
        return Account.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .accountNo(po.getAccountNo())
                .ownerType(AccountOwnerType.fromCode(po.getOwnerType()))
                .ownerId(nz(po.getOwnerId()))
                .accountType(AccountType.fromCode(po.getAccountType()))
                .currency(po.getCurrency())
                .status(AccountStatus.fromCode(po.getStatus()))
                .availableBalance(nz(po.getAvailableBalance()))
                .frozenBalance(nz(po.getFrozenBalance()))
                .totalBalance(nz(po.getTotalBalance()))
                .totalIncome(nz(po.getTotalIncome()))
                .totalExpense(nz(po.getTotalExpense()))
                .version(nz(po.getVersion()))
                .openedAt(po.getOpenedAt())
                .closedAt(po.getClosedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
