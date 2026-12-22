package com.kemall.account.account.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.account.application.support.AccountEventPayloads;
import com.kemall.account.account.controller.dto.AccountResp;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountType;
import com.kemall.account.account.domain.model.Money;
import com.kemall.account.account.domain.repository.AccountRepository;
import com.kemall.account.outbox.application.service.AccountOutboxWriter;
import com.kemall.account.outbox.domain.model.OutboxMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * 账户开户应用服务。
 *
 * <p>防重复开户：uk_account_owner（tenant, shop, owner_type, owner_id, account_type, currency）
 * 唯一。先按键查询，命中即幂等返回已有账户（不报错、不重复开户）；并发下由唯一键兜底，
 * 插入冲突后回查并返回赢家账户。开户与 ACCOUNT_OPENED 事件同事务提交
 * （aggregate_version = 0）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountOpenAppService {

    /** 账户号前缀（AC + 雪花 ID） */
    public static final String ACCOUNT_NO_PREFIX = "AC";

    private final AccountRepository accountRepository;

    private final AccountOutboxWriter outboxWriter;

    /**
     * 开户（已存在则幂等返回）。
     *
     * @param tenantId  租户 ID（平台账户为 0）
     * @param shopId    店铺 ID（非店铺维度为 0）
     * @param ownerType 归属类型
     * @param ownerId   归属主体 ID（平台账户为 0）
     */
    @Transactional(rollbackFor = Exception.class)
    public AccountResp open(long tenantId, long shopId, AccountOwnerType ownerType, long ownerId,
                            AccountType accountType, String currency) {
        String normalized = Money.normalizeCurrency(currency);
        Optional<Account> existing = accountRepository.findByOwner(tenantId, shopId, ownerType,
                ownerId, accountType, normalized);
        if (existing.isPresent()) {
            log.info("[ACCOUNT] 账户已存在，幂等返回 accountNo={} tenantId={} shopId={} ownerType={} ownerId={}",
                    existing.get().getAccountNo(), tenantId, shopId, ownerType.code(), ownerId);
            return AccountResp.from(existing.get());
        }

        LocalDateTime now = LocalDateTime.now();
        long accountId = IdWorker.getId();
        Account account = Account.open(accountId, tenantId, shopId, ACCOUNT_NO_PREFIX + accountId,
                ownerType, ownerId, accountType, normalized, now);
        try {
            accountRepository.save(account);
        } catch (DuplicateKeyException e) {
            // 并发同维度开户：唯一键兜底，回查返回赢家账户
            return accountRepository.findByOwner(tenantId, shopId, ownerType, ownerId, accountType,
                            normalized)
                    .map(AccountResp::from)
                    .orElseThrow(() -> new AccountBusinessException(
                            AccountErrorCode.ACCOUNT_OPEN_CONFLICT,
                            Map.of("tenantId", String.valueOf(tenantId),
                                    "shopId", String.valueOf(shopId),
                                    "ownerType", String.valueOf(ownerType.code()),
                                    "ownerId", String.valueOf(ownerId))));
        }

        outboxWriter.write(OutboxMessage.EVENT_ACCOUNT_OPENED,
                OutboxMessage.EVENT_ID_PREFIX_OPENED + account.getAccountNo(),
                tenantId, shopId, account.getId(), account.getVersion(),
                AccountEventPayloads.opened(account));
        log.info("[ACCOUNT] 开户成功 accountNo={} tenantId={} shopId={} ownerType={} ownerId={} type={} currency={}",
                account.getAccountNo(), tenantId, shopId, ownerType.code(), ownerId,
                accountType.code(), normalized);
        return AccountResp.from(account);
    }
}
