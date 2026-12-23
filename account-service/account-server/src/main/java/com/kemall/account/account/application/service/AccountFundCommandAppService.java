package com.kemall.account.account.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.account.account.application.dto.FreezeSettleCommand;
import com.kemall.account.account.application.dto.FundCommand;
import com.kemall.account.account.application.dto.FundCommandResp;
import com.kemall.account.account.application.support.AccountEventPayloads;
import com.kemall.account.account.application.support.AccountOperationGate;
import com.kemall.account.account.application.support.LedgerWriter;
import com.kemall.account.account.application.support.RequestHashes;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountFreeze;
import com.kemall.account.account.domain.model.AccountTransaction;
import com.kemall.account.account.domain.model.Money;
import com.kemall.account.account.domain.model.TransactionStatus;
import com.kemall.account.account.domain.model.TransactionType;
import com.kemall.account.account.domain.repository.AccountFreezeRepository;
import com.kemall.account.account.domain.repository.AccountRepository;
import com.kemall.account.account.domain.repository.AccountTransactionRepository;
import com.kemall.account.account.domain.repository.BalanceChangeCommand;
import com.kemall.account.account.domain.repository.BalanceOp;
import com.kemall.account.outbox.application.service.AccountOutboxWriter;
import com.kemall.account.outbox.domain.model.OutboxMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 资金命令应用服务（充值 / 扣款 / 冻结 / 核销 / 解冻 / 退款）。
 *
 * <p>统一管线（全部在同一本地事务内）：</p>
 * <ol>
 *   <li>定位账户 + 归属强校验（{@code ownershipCheck} 由控制器按调用方角色注入，
 *       见 {@code AccountOwnershipGuard}）；</li>
 *   <li>幂等裁决（{@link AccountOperationGate#prepare}，REQUIRES_NEW 占位）；</li>
 *   <li>账户行锁 + 领域校验（状态 / 余额 / 币种）；</li>
 *   <li>业务事件幂等回查（uk_business_event，重试自愈）；</li>
 *   <li>余额条件更新（状态限定 + 余额守卫 + version，禁止负余额）；</li>
 *   <li>交易落库（uk_business_event 兜底）→ 账本追加 → 幂等成功结论 →
 *       ACCOUNT_BALANCE_CHANGED 事件。</li>
 * </ol>
 *
 * <p>冻结命令额外落 account_freeze（uk_business_freeze，同业务单唯一在途冻结）；
 * 核销 / 解冻按 uk_business_freeze 行锁定位冻结记录，V1 全额口径，V1 全额。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountFundCommandAppService {

    private static final String RESULT_SUCCESS = "SUCCESS";

    private final AccountRepository accountRepository;

    private final AccountTransactionRepository transactionRepository;

    private final AccountFreezeRepository freezeRepository;

    private final AccountOperationGate operationGate;

    private final LedgerWriter ledgerWriter;

    private final AccountOutboxWriter outboxWriter;

    private final ObjectMapper objectMapper;

    /**
     * 充值入账（可用 + 总额 + 累计收入）。
     */
    @Transactional(rollbackFor = Exception.class)
    public FundCommandResp recharge(FundCommand cmd, Consumer<Account> ownershipCheck) {
        return executeSimple(cmd, TransactionType.CREDIT, "RECHARGE", ownershipCheck);
    }

    /**
     * 退款入账（可用 + 总额 + 累计收入；每笔退款独立 businessEventNo，支持多次部分退款）。
     */
    @Transactional(rollbackFor = Exception.class)
    public FundCommandResp refund(FundCommand cmd, Consumer<Account> ownershipCheck) {
        return executeSimple(cmd, TransactionType.REFUND_CREDIT, "REFUND", ownershipCheck);
    }

    /**
     * 余额直接扣款（仅正常账户，禁止负余额）。
     */
    @Transactional(rollbackFor = Exception.class)
    public FundCommandResp debit(FundCommand cmd, Consumer<Account> ownershipCheck) {
        return executeSimple(cmd, TransactionType.DEBIT, "ORDER", ownershipCheck);
    }

    /**
     * 余额冻结（可用转冻结，同业务单只允许一笔在途冻结）。
     */
    @Transactional(rollbackFor = Exception.class)
    public FundCommandResp freeze(FundCommand cmd, Consumer<Account> ownershipCheck) {
        return executeFreeze(cmd, ownershipCheck);
    }

    /**
     * 冻结资金核销（V1 全额；冻结记录 终态复用拒绝）。
     */
    @Transactional(rollbackFor = Exception.class)
    public FundCommandResp captureFreeze(FreezeSettleCommand cmd, Consumer<Account> ownershipCheck) {
        return executeSettle(cmd, TransactionType.CAPTURE_FROZEN, ownershipCheck);
    }

    /**
     * 冻结资金解冻（V1 全额，冻结转回可用）。
     */
    @Transactional(rollbackFor = Exception.class)
    public FundCommandResp releaseFreeze(FreezeSettleCommand cmd, Consumer<Account> ownershipCheck) {
        return executeSettle(cmd, TransactionType.RELEASE_FROZEN, ownershipCheck);
    }

    // ------------------------------------------------------------------
    // 充值 / 扣款 / 退款（单笔简单命令）
    // ------------------------------------------------------------------

    private FundCommandResp executeSimple(FundCommand cmd, TransactionType type,
                                          String defaultBusinessType, Consumer<Account> ownershipCheck) {
        requireKey(cmd.idempotencyKey());
        requireBusiness(cmd);
        Account located = requireAccount(cmd.tenantId(), cmd.shopId(), cmd.accountId());
        ownershipCheck.accept(located);
        String currency = normalizeSameCurrency(located, cmd.currency());

        String requestHash = RequestHashes.of(cmd.accountId(), type.code(), cmd.amount(), currency,
                cmd.businessType(), cmd.businessNo(), cmd.businessEventNo(), cmd.businessRefId());
        AccountOperationGate.Outcome outcome = operationGate.prepare(cmd.tenantId(), cmd.shopId(),
                cmd.accountId(), type, cmd.idempotencyKey(), requestHash);
        if (outcome.replay()) {
            return deserialize(outcome.payload());
        }
        Long operationId = outcome.operation().getId();
        try {
            Account account = requireAccountForUpdate(cmd.tenantId(), cmd.shopId(), cmd.accountId());
            LocalDateTime now = LocalDateTime.now();
            long amount = cmd.amount();
            BalanceOp op;
            long availableDelta;
            long frozenDelta = 0L;
            switch (type) {
                case CREDIT, REFUND_CREDIT -> {
                    account.credit(amount, now);
                    op = BalanceOp.CREDIT;
                    availableDelta = amount;
                }
                case DEBIT -> {
                    account.debit(amount, now);
                    op = BalanceOp.DEBIT;
                    availableDelta = -amount;
                }
                default -> throw new AccountBusinessException(AccountErrorCode.TRANSACTION_TYPE_INVALID,
                        Map.of("type", type.name()));
            }
            long totalDelta = availableDelta + frozenDelta;

            String businessType = blankToDefault(cmd.businessType(), defaultBusinessType);
            Optional<AccountTransaction> existed = transactionRepository.findByBusinessEvent(
                    cmd.tenantId(), cmd.shopId(), cmd.accountId(), businessType,
                    cmd.businessEventNo(), type);
            if (existed.isPresent()) {
                Account current = requireAccountForUpdate(cmd.tenantId(), cmd.shopId(), cmd.accountId());
                FundCommandResp replayed = FundCommandResp.replay(current, existed.get(), null);
                operationGate.markSuccess(operationId, existed.get().getId(), RESULT_SUCCESS,
                        "业务事件已记账，返回既有交易", toJson(replayed));
                log.info("[ACCOUNT][FUND] 业务事件幂等命中 type={} businessNo={} eventNo={} txNo={}",
                        type, cmd.businessNo(), cmd.businessEventNo(), existed.get().getTransactionNo());
                return replayed;
            }

            if (!accountRepository.applyBalanceChange(new BalanceChangeCommand(cmd.tenantId(),
                    cmd.shopId(), cmd.accountId(), op, amount, account.getVersion(), now))) {
                throw versionConflict(cmd.accountId());
            }
            account.setVersion(account.getVersion() + 1);

            AccountTransaction tx = buildTransaction(cmd, type, businessType, amount, currency,
                    account.getId(), now, null);
            transactionRepository.save(tx);
            ledgerWriter.append(account, tx, availableDelta, frozenDelta);

            FundCommandResp resp = FundCommandResp.of(account, tx, null);
            operationGate.markSuccess(operationId, tx.getId(), RESULT_SUCCESS, null, toJson(resp));
            writeBalanceChanged(account, tx, availableDelta, frozenDelta, totalDelta);
            log.info("[ACCOUNT][FUND] {} 成功 accountNo={} txNo={} amount={} businessNo={} version={}",
                    type, account.getAccountNo(), tx.getTransactionNo(), amount,
                    cmd.businessNo(), account.getVersion());
            return resp;
        } catch (Exception e) {
            markFailedQuietly(operationId, e);
            throw e;
        }
    }

    // ------------------------------------------------------------------
    // 冻结
    // ------------------------------------------------------------------

    private FundCommandResp executeFreeze(FundCommand cmd, Consumer<Account> ownershipCheck) {
        requireKey(cmd.idempotencyKey());
        requireBusiness(cmd);
        Account located = requireAccount(cmd.tenantId(), cmd.shopId(), cmd.accountId());
        ownershipCheck.accept(located);
        String currency = normalizeSameCurrency(located, cmd.currency());

        String requestHash = RequestHashes.of(cmd.accountId(), TransactionType.FREEZE.code(),
                cmd.amount(), currency, cmd.businessType(), cmd.businessNo());
        AccountOperationGate.Outcome outcome = operationGate.prepare(cmd.tenantId(), cmd.shopId(),
                cmd.accountId(), TransactionType.FREEZE, cmd.idempotencyKey(), requestHash);
        if (outcome.replay()) {
            return deserialize(outcome.payload());
        }
        Long operationId = outcome.operation().getId();
        try {
            Account account = requireAccountForUpdate(cmd.tenantId(), cmd.shopId(), cmd.accountId());
            LocalDateTime now = LocalDateTime.now();
            long amount = cmd.amount();
            String businessType = blankToDefault(cmd.businessType(), "ORDER");

            // 业务冻结幂等回查：同业务单已有冻结记录 → 返回既有冻结交易（重试自愈）
            Optional<AccountFreeze> existedFreeze = freezeRepository.findByBusiness(cmd.tenantId(),
                    cmd.shopId(), cmd.accountId(), businessType, cmd.businessNo());
            if (existedFreeze.isPresent()) {
                AccountFreeze existed = existedFreeze.get();
                AccountTransaction existedTx = transactionRepository.findById(cmd.tenantId(),
                        cmd.shopId(), cmd.accountId(), existed.getFreezeTransactionId())
                        .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.FREEZE_NOT_FOUND,
                                Map.of("freezeNo", String.valueOf(existed.getFreezeNo()))));
                Account current = requireAccountForUpdate(cmd.tenantId(), cmd.shopId(), cmd.accountId());
                FundCommandResp replayed = FundCommandResp.replay(current, existedTx, existed.getFreezeNo());
                operationGate.markSuccess(operationId, existedTx.getId(), RESULT_SUCCESS,
                        "业务单已冻结，返回既有冻结", toJson(replayed));
                log.info("[ACCOUNT][FUND] 业务冻结幂等命中 businessNo={} freezeNo={} txNo={}",
                        cmd.businessNo(), existed.getFreezeNo(), existedTx.getTransactionNo());
                return replayed;
            }

            account.freezeBalance(amount, now);
            if (!accountRepository.applyBalanceChange(new BalanceChangeCommand(cmd.tenantId(),
                    cmd.shopId(), cmd.accountId(), BalanceOp.FREEZE, amount,
                    account.getVersion(), now))) {
                throw versionConflict(cmd.accountId());
            }
            account.setVersion(account.getVersion() + 1);

            AccountTransaction tx = buildTransaction(cmd, TransactionType.FREEZE, businessType,
                    amount, currency, account.getId(), now, null);
            transactionRepository.save(tx);

            AccountFreeze freeze = AccountFreeze.frozen(IdWorker.getId(), cmd.tenantId(), cmd.shopId(),
                    cmd.accountId(), "FRZ" + tx.getId(), businessType, cmd.businessNo(), amount,
                    currency, tx.getId(), null, now);
            freezeRepository.save(freeze);

            ledgerWriter.append(account, tx, -amount, amount);
            FundCommandResp resp = FundCommandResp.of(account, tx, freeze.getFreezeNo());
            operationGate.markSuccess(operationId, tx.getId(), RESULT_SUCCESS, null, toJson(resp));
            writeBalanceChanged(account, tx, -amount, amount, 0L);
            log.info("[ACCOUNT][FUND] FREEZE 成功 accountNo={} txNo={} freezeNo={} amount={} businessNo={} version={}",
                    account.getAccountNo(), tx.getTransactionNo(), freeze.getFreezeNo(), amount,
                    cmd.businessNo(), account.getVersion());
            return resp;
        } catch (Exception e) {
            markFailedQuietly(operationId, e);
            throw e;
        }
    }

    // ------------------------------------------------------------------
    // 核销 / 解冻（V1 全额）
    // ------------------------------------------------------------------

    private FundCommandResp executeSettle(FreezeSettleCommand cmd, TransactionType type,
                                          Consumer<Account> ownershipCheck) {
        requireKey(cmd.idempotencyKey());
        if (isBlank(cmd.businessType()) || isBlank(cmd.businessNo())) {
            throw new AccountBusinessException(AccountErrorCode.FUND_BUSINESS_REQUIRED);
        }
        Account located = requireAccount(cmd.tenantId(), cmd.shopId(), cmd.accountId());
        ownershipCheck.accept(located);

        String requestHash = RequestHashes.of(cmd.accountId(), type.code(),
                cmd.businessType(), cmd.businessNo());
        AccountOperationGate.Outcome outcome = operationGate.prepare(cmd.tenantId(), cmd.shopId(),
                cmd.accountId(), type, cmd.idempotencyKey(), requestHash);
        if (outcome.replay()) {
            return deserialize(outcome.payload());
        }
        Long operationId = outcome.operation().getId();
        try {
            // 冻结记录行锁：定位 → 行锁重读 → 状态机校验（终态复用拒绝）
            AccountFreeze foundFreeze = freezeRepository.findByBusiness(cmd.tenantId(), cmd.shopId(),
                    cmd.accountId(), cmd.businessType(), cmd.businessNo())
                    .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.FREEZE_NOT_FOUND,
                            Map.of("businessType", String.valueOf(cmd.businessType()),
                                    "businessNo", String.valueOf(cmd.businessNo()))));
            AccountFreeze freeze = freezeRepository.findByIdForUpdate(cmd.tenantId(), cmd.shopId(),
                    foundFreeze.getId())
                    .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.FREEZE_NOT_FOUND,
                            Map.of("freezeId", String.valueOf(foundFreeze.getId()))));
            freeze.assertOperable();

            long amount = freeze.getAmount();
            String businessEventNo = blankToDefault(cmd.businessEventNo(), cmd.businessNo()
                    + (type == TransactionType.CAPTURE_FROZEN ? "-CAPTURE" : "-RELEASE"));

            Account account = requireAccountForUpdate(cmd.tenantId(), cmd.shopId(), cmd.accountId());
            LocalDateTime now = LocalDateTime.now();
            long availableDelta = 0L;
            long frozenDelta;
            long totalDelta;
            BalanceOp op;
            if (type == TransactionType.CAPTURE_FROZEN) {
                account.captureFrozen(amount, now);
                op = BalanceOp.CAPTURE;
                frozenDelta = -amount;
                totalDelta = -amount;
            } else {
                account.releaseFrozen(amount, now);
                op = BalanceOp.RELEASE;
                frozenDelta = -amount;
                totalDelta = 0L;
                availableDelta = amount;
            }

            Optional<AccountTransaction> existed = transactionRepository.findByBusinessEvent(
                    cmd.tenantId(), cmd.shopId(), cmd.accountId(), freeze.getBusinessType(),
                    businessEventNo, type);
            if (existed.isPresent()) {
                Account current = requireAccountForUpdate(cmd.tenantId(), cmd.shopId(), cmd.accountId());
                FundCommandResp replayed = FundCommandResp.replay(current, existed.get(),
                        freeze.getFreezeNo());
                operationGate.markSuccess(operationId, existed.get().getId(), RESULT_SUCCESS,
                        "结算事件已记账，返回既有交易", toJson(replayed));
                return replayed;
            }

            if (!accountRepository.applyBalanceChange(new BalanceChangeCommand(cmd.tenantId(),
                    cmd.shopId(), cmd.accountId(), op, amount, account.getVersion(), now))) {
                throw versionConflict(cmd.accountId());
            }
            account.setVersion(account.getVersion() + 1);

            long txId = IdWorker.getId();
            AccountTransaction tx = AccountTransaction.builder()
                    .id(txId)
                    .tenantId(cmd.tenantId())
                    .shopId(cmd.shopId())
                    .accountId(cmd.accountId())
                    .transactionNo("TX" + txId)
                    .transactionType(type)
                    .amount(amount)
                    .currency(freeze.getCurrency())
                    .businessType(freeze.getBusinessType())
                    .businessNo(freeze.getBusinessNo())
                    .businessEventNo(businessEventNo)
                    .relatedTransactionId(freeze.getFreezeTransactionId())
                    .status(TransactionStatus.SUCCESS)
                    .remark(cmd.remark())
                    .occurredAt(now)
                    .createdAt(now)
                    .build();
            transactionRepository.save(tx);

            if (type == TransactionType.CAPTURE_FROZEN) {
                freeze.capture(tx.getId(), now);
            } else {
                freeze.release(tx.getId(), now);
            }
            freezeRepository.update(freeze);

            ledgerWriter.append(account, tx, availableDelta, frozenDelta);
            FundCommandResp resp = FundCommandResp.of(account, tx, freeze.getFreezeNo());
            operationGate.markSuccess(operationId, tx.getId(), RESULT_SUCCESS, null, toJson(resp));
            writeBalanceChanged(account, tx, availableDelta, frozenDelta, totalDelta);
            log.info("[ACCOUNT][FUND] {} 成功 accountNo={} txNo={} freezeNo={} amount={} version={}",
                    type, account.getAccountNo(), tx.getTransactionNo(), freeze.getFreezeNo(),
                    amount, account.getVersion());
            return resp;
        } catch (Exception e) {
            markFailedQuietly(operationId, e);
            throw e;
        }
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private Account requireAccount(long tenantId, long shopId, long accountId) {
        return accountRepository.findById(tenantId, shopId, accountId)
                .orElseThrow(() -> notFound(accountId));
    }

    private Account requireAccountForUpdate(long tenantId, long shopId, long accountId) {
        return accountRepository.findByIdForUpdate(tenantId, shopId, accountId)
                .orElseThrow(() -> notFound(accountId));
    }

    private AccountBusinessException notFound(long accountId) {
        return new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                Map.of("accountId", String.valueOf(accountId)));
    }

    private AccountBusinessException versionConflict(long accountId) {
        return new AccountBusinessException(AccountErrorCode.ACCOUNT_VERSION_CONFLICT,
                Map.of("accountId", String.valueOf(accountId)));
    }

    /**
     * 币种归一并校验与账户一致（跨币种拒绝）。
     */
    private String normalizeSameCurrency(Account account, String currency) {
        String normalized = Money.normalizeCurrency(currency);
        if (!normalized.equals(account.getCurrency())) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_CURRENCY_INVALID,
                    Map.of("accountCurrency", account.getCurrency(),
                            "requestCurrency", normalized));
        }
        return normalized;
    }

    private void requireKey(String idempotencyKey) {
        if (isBlank(idempotencyKey)) {
            throw new AccountBusinessException(AccountErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        }
    }

    private void requireBusiness(FundCommand cmd) {
        if (isBlank(cmd.businessNo()) || isBlank(cmd.businessEventNo())) {
            throw new AccountBusinessException(AccountErrorCode.FUND_BUSINESS_REQUIRED);
        }
    }

    private AccountTransaction buildTransaction(FundCommand cmd, TransactionType type,
                                                String businessType, long amount, String currency,
                                                long accountId, LocalDateTime now,
                                                Long relatedTransactionId) {
        long txId = IdWorker.getId();
        return AccountTransaction.builder()
                .id(txId)
                .tenantId(cmd.tenantId())
                .shopId(cmd.shopId())
                .accountId(accountId)
                .transactionNo("TX" + txId)
                .transactionType(type)
                .amount(amount)
                .currency(currency)
                .businessType(businessType)
                .businessNo(cmd.businessNo())
                .businessEventNo(cmd.businessEventNo())
                .businessRefId(cmd.businessRefId())
                .relatedTransactionId(relatedTransactionId)
                .status(TransactionStatus.SUCCESS)
                .remark(cmd.remark())
                .occurredAt(now)
                .createdAt(now)
                .build();
    }

    private void writeBalanceChanged(Account account, AccountTransaction tx, long availableDelta,
                                     long frozenDelta, long totalDelta) {
        outboxWriter.write(OutboxMessage.EVENT_ACCOUNT_BALANCE_CHANGED,
                OutboxMessage.EVENT_ID_PREFIX_BALANCE_CHANGED + tx.getTransactionNo(),
                account.getTenantId(), account.getShopId(), account.getId(), account.getVersion(),
                AccountEventPayloads.balanceChanged(account, tx, availableDelta, frozenDelta, totalDelta));
    }

    private void markFailedQuietly(Long operationId, Exception cause) {
        try {
            String code = cause instanceof AccountBusinessException abe && abe.getCode() != null
                    ? String.valueOf(abe.getCode()) : "FUND_FAILED";
            operationGate.markFailed(operationId, code, cause.getMessage());
        } catch (Exception e) {
            log.warn("[ACCOUNT][FUND] 幂等失败结论写入异常 operationId={} {}", operationId, e.getMessage());
        }
    }

    private String toJson(FundCommandResp resp) {
        try {
            return objectMapper.writeValueAsString(resp);
        } catch (JsonProcessingException e) {
            throw new AccountBusinessException(AccountErrorCode.OUTBOX_PAYLOAD_INVALID,
                    Map.of("rule", "fund command resp serialize failed"));
        }
    }

    private FundCommandResp deserialize(String payload) {
        if (isBlank(payload)) {
            throw new AccountBusinessException(AccountErrorCode.OPERATION_STATUS_INVALID,
                    Map.of("rule", "replay payload missing"));
        }
        try {
            return objectMapper.readValue(payload, FundCommandResp.class);
        } catch (JsonProcessingException e) {
            throw new AccountBusinessException(AccountErrorCode.OPERATION_STATUS_INVALID,
                    Map.of("rule", "replay payload corrupted"));
        }
    }

    private String blankToDefault(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
