package com.kemall.account.account.application.support;

import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountLedger;
import com.kemall.account.account.domain.model.AccountTransaction;
import com.kemall.account.account.domain.repository.AccountLedgerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 账本写入器：每笔余额变动追加一条不可变账本（快照取变动后的账户余额）。
 *
 * <p>调用约定：必须与「账户余额改写 + 交易落库」处于同一本地事务，且传入的是
 * <b>已完成余额改写</b>的账户对象；{@code total_delta = available_delta + frozen_delta}
 * 与余额守恒由仓储落库前校验，违反即整单回滚。</p>
 */
@Component
@RequiredArgsConstructor
public class LedgerWriter {

    private final AccountLedgerRepository ledgerRepository;

    /**
     * 追加一笔账本记录（sequence_no 固定为 1：一笔交易一条账本）。
     *
     * @param accountAfter   余额变动后的账户（余额快照来源）
     * @param transaction    已落库的交易（类型/币种/业务单号/备注来源）
     * @param availableDelta 可用余额增量（正=增，负=减）
     * @param frozenDelta    冻结余额增量（正=增，负=减）
     */
    public void append(Account accountAfter, AccountTransaction transaction, long availableDelta,
                       long frozenDelta) {
        LocalDateTime occurredAt = transaction.getOccurredAt() == null
                ? LocalDateTime.now() : transaction.getOccurredAt();
        AccountLedger ledger = AccountLedger.builder()
                .tenantId(accountAfter.getTenantId())
                .shopId(accountAfter.getShopId())
                .accountId(accountAfter.getId())
                .transactionId(transaction.getId())
                .transactionNo(transaction.getTransactionNo())
                .sequenceNo(1)
                .transactionType(transaction.getTransactionType())
                .availableDelta(availableDelta)
                .frozenDelta(frozenDelta)
                .totalDelta(AccountLedger.totalDeltaOf(availableDelta, frozenDelta))
                .availableBalance(accountAfter.getAvailableBalance())
                .frozenBalance(accountAfter.getFrozenBalance())
                .totalBalance(accountAfter.getTotalBalance())
                .currency(accountAfter.getCurrency())
                .businessType(transaction.getBusinessType())
                .businessNo(transaction.getBusinessNo())
                .remark(transaction.getRemark())
                .createdAt(occurredAt)
                .build();
        ledgerRepository.saveBatch(List.of(ledger));
    }
}
