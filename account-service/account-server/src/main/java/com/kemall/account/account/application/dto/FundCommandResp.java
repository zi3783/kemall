package com.kemall.account.account.application.dto;

import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountTransaction;
import com.kemall.account.account.domain.model.TransactionType;

import java.time.LocalDateTime;

/**
 * 资金命令结果（同时作为幂等重放快照 result_payload 的结构，Jackson 按 record 往返）。
 */
public record FundCommandResp(
        Long accountId,
        String accountNo,
        long availableBalance,
        long frozenBalance,
        long totalBalance,
        long version,
        Long transactionId,
        String transactionNo,
        int transactionType,
        long amount,
        String currency,
        String businessType,
        String businessNo,
        String businessEventNo,
        String freezeNo,
        String status,
        LocalDateTime occurredAt
) {

    /**
     * 以变动后的账户与已落库交易构建结果快照。
     *
     * @param freezeNo 冻结命令返回冻结号，其余为 null
     */
    public static FundCommandResp of(Account accountAfter, AccountTransaction transaction,
                                     String freezeNo) {
        return new FundCommandResp(accountAfter.getId(), accountAfter.getAccountNo(),
                accountAfter.getAvailableBalance(), accountAfter.getFrozenBalance(),
                accountAfter.getTotalBalance(), accountAfter.getVersion(),
                transaction.getId(), transaction.getTransactionNo(),
                transaction.getTransactionType().code(), transaction.getAmount(),
                transaction.getCurrency(), transaction.getBusinessType(),
                transaction.getBusinessNo(), transaction.getBusinessEventNo(),
                freezeNo, transaction.getStatus().name(), transaction.getOccurredAt());
    }

    /**
     * 业务事件幂等命中（重放既有交易）时的结果构建。
     */
    public static FundCommandResp replay(Account currentAccount, AccountTransaction transaction,
                                         String freezeNo) {
        return of(currentAccount, transaction, freezeNo);
    }

    public TransactionType type() {
        return TransactionType.fromCode(transactionType);
    }
}
