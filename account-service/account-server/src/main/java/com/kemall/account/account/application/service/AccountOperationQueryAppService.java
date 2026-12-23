package com.kemall.account.account.application.service;

import com.kemall.account.account.application.support.AccountOwnershipGuard;
import com.kemall.account.account.controller.dto.AccountOperationResp;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOperation;
import com.kemall.account.account.domain.repository.AccountOperationRepository;
import com.kemall.account.account.domain.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.function.Consumer;

/**
 * 资金操作结果查询（按幂等键，只读，不消耗幂等键）。
 *
 * <p>先定位账户并做归属强校验（越权按账户不存在处理），再按幂等键查最近一条操作；
 * 未找到返回 53029。返回体含 {@code resultPayload}（首次成功结果快照），
 * 调用方可直接解析为命令响应结构。</p>
 */
@Service
@RequiredArgsConstructor
public class AccountOperationQueryAppService {

    private final AccountRepository accountRepository;

    private final AccountOperationRepository operationRepository;

    public AccountOperationResp byKey(long tenantId, long shopId, long accountId, String idempotencyKey,
                                      Consumer<Account> ownershipCheck) {
        Account account = accountRepository.findById(tenantId, shopId, accountId)
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                        Map.of("accountId", String.valueOf(accountId))));
        ownershipCheck.accept(account);
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new AccountBusinessException(AccountErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        }
        AccountOperation operation = operationRepository
                .findLatestByKey(tenantId, shopId, accountId, idempotencyKey.trim())
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.OPERATION_NOT_FOUND,
                        Map.of("idempotencyKey", idempotencyKey.trim())));
        return AccountOperationResp.from(operation);
    }
}
