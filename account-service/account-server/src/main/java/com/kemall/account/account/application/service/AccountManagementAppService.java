package com.kemall.account.account.application.service;

import com.kemall.account.account.application.support.AccountEventPayloads;
import com.kemall.account.account.controller.dto.AccountResp;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountStatus;
import com.kemall.account.account.domain.repository.AccountRepository;
import com.kemall.account.outbox.application.service.AccountOutboxWriter;
import com.kemall.account.outbox.domain.model.OutboxMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 账户状态管理应用服务（冻结 / 解冻 / 关闭）。
 *
 * <p>状态机：正常 ⇄ 冻结；正常/冻结 → 已关闭（终态）。关闭要求可用余额与冻结余额
 * 均为零（53010）。所有变更在账户行锁内完成，更新走乐观锁；变更与
 * ACCOUNT_STATUS_CHANGED 事件同事务提交，操作人落应用审计日志
 * （不新增审计表，事件即为审计流水）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountManagementAppService {

    private final AccountRepository accountRepository;

    private final AccountOutboxWriter outboxWriter;

    /**
     * 冻结账户（正常 → 冻结）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AccountResp freeze(long tenantId, long shopId, long accountId, Long operatorId) {
        return transition(tenantId, shopId, accountId, AccountStatus.FROZEN, operatorId);
    }

    /**
     * 解冻账户（冻结 → 正常）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AccountResp unfreeze(long tenantId, long shopId, long accountId, Long operatorId) {
        return transition(tenantId, shopId, accountId, AccountStatus.ACTIVE, operatorId);
    }

    /**
     * 关闭账户（终态，要求余额为零）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AccountResp close(long tenantId, long shopId, long accountId, Long operatorId) {
        return transition(tenantId, shopId, accountId, AccountStatus.CLOSED, operatorId);
    }

    private AccountResp transition(long tenantId, long shopId, long accountId,
                                   AccountStatus target, Long operatorId) {
        Account account = accountRepository.findByIdForUpdate(tenantId, shopId, accountId)
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                        Map.of("accountId", String.valueOf(accountId))));
        AccountStatus from = account.getStatus();
        LocalDateTime now = LocalDateTime.now();
        switch (target) {
            case FROZEN -> account.freeze(now);
            case ACTIVE -> account.unfreeze(now);
            case CLOSED -> account.close(now);
        }
        accountRepository.update(account);
        outboxWriter.write(OutboxMessage.EVENT_ACCOUNT_STATUS_CHANGED,
                OutboxMessage.EVENT_ID_PREFIX_STATUS_CHANGED + account.getAccountNo()
                        + ":" + account.getVersion(),
                tenantId, shopId, account.getId(), account.getVersion(),
                AccountEventPayloads.statusChanged(account, from, operatorId, now));
        log.info("[ACCOUNT][AUDIT] 账户状态变更 accountNo={} tenantId={} shopId={} from={} to={}"
                        + " operatorId={} version={}",
                account.getAccountNo(), tenantId, shopId,
                from == null ? null : from.code(), target.code(), operatorId, account.getVersion());
        return AccountResp.from(account);
    }
}
