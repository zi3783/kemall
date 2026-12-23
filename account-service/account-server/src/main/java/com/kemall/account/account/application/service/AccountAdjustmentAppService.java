package com.kemall.account.account.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.account.application.dto.AdjustmentResp;
import com.kemall.account.account.application.dto.ApplyAdjustmentCommand;
import com.kemall.account.account.application.support.AccountEventPayloads;
import com.kemall.account.account.application.support.LedgerWriter;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountAdjustment;
import com.kemall.account.account.domain.model.AccountTransaction;
import com.kemall.account.account.domain.model.AdjustmentStatus;
import com.kemall.account.account.domain.model.AdjustmentType;
import com.kemall.account.account.domain.model.TransactionStatus;
import com.kemall.account.account.domain.model.TransactionType;
import com.kemall.account.account.domain.repository.AccountAdjustmentRepository;
import com.kemall.account.account.domain.repository.AccountRepository;
import com.kemall.account.account.domain.repository.AccountTransactionRepository;
import com.kemall.account.account.domain.repository.BalanceChangeCommand;
import com.kemall.account.account.domain.repository.BalanceOp;
import com.kemall.account.outbox.application.service.AccountOutboxWriter;
import com.kemall.account.outbox.domain.model.OutboxMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 人工调账应用服务：申请 → 审批 → 执行。
 *
 * <p>状态机（{@link AdjustmentStatus}）：待审批(0) → 通过(1)/拒绝(2)/取消(4)；
 * 通过 → 已执行(3)。申请人与审批人必须不同（53054 + DB CHECK）。</p>
 *
 * <p>执行幂等：调整单行锁 + 状态机（APPROVED → EXECUTED）+ uk_business_event
 * （tenant, shop, account, ADJUSTMENT, adjustmentNo, 交易类型 7）+ uk_adjustment_transaction
 * 三重兜底；已执行单重复执行幂等返回既有交易。执行走资金命令同款管线：
 * 行锁账户 → 领域校验 → 余额条件更新 → 交易 → 账本 → ACCOUNT_BALANCE_CHANGED 事件。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountAdjustmentAppService {

    private final AccountAdjustmentRepository adjustmentRepository;

    private final AccountRepository accountRepository;

    private final AccountTransactionRepository transactionRepository;

    private final LedgerWriter ledgerWriter;

    private final AccountOutboxWriter outboxWriter;

    /**
     * 调账申请（建单，不产生资金变动）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AdjustmentResp apply(ApplyAdjustmentCommand cmd, Consumer<Account> ownershipCheck) {
        Account account = accountRepository.findById(cmd.tenantId(), cmd.shopId(), cmd.accountId())
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                        Map.of("accountId", String.valueOf(cmd.accountId()))));
        ownershipCheck.accept(account);
        AdjustmentType type = AdjustmentType.fromCode(cmd.adjustmentType());
        if (cmd.amount() <= 0L) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_AMOUNT_INVALID,
                    Map.of("amount", String.valueOf(cmd.amount())));
        }
        if (isBlank(cmd.reasonCode()) || isBlank(cmd.reasonDesc())) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_AMOUNT_INVALID,
                    Map.of("rule", "reasonCode/reasonDesc required"));
        }

        LocalDateTime now = LocalDateTime.now();
        long id = IdWorker.getId();
        AccountAdjustment adjustment = AccountAdjustment.builder()
                .id(id)
                .tenantId(cmd.tenantId())
                .shopId(cmd.shopId())
                .accountId(cmd.accountId())
                .adjustmentNo("ADJ" + id)
                .adjustmentType(type)
                .amount(cmd.amount())
                .reasonCode(cmd.reasonCode())
                .reasonDesc(cmd.reasonDesc())
                .status(AdjustmentStatus.PENDING)
                .applicantId(cmd.applicantId())
                .appliedAt(now)
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            adjustmentRepository.save(adjustment);
        } catch (DuplicateKeyException e) {
            // uk_adjustment_no 并发兜底
            throw new AccountBusinessException(AccountErrorCode.ADJUSTMENT_STATUS_INVALID,
                    Map.of("adjustmentNo", adjustment.getAdjustmentNo(), "rule", "并发重复申请"));
        }
        log.info("[ACCOUNT][ADJUSTMENT] 调账申请 adjustmentNo={} accountId={} type={} amount={} applicant={}",
                adjustment.getAdjustmentNo(), cmd.accountId(), type.code(), cmd.amount(),
                cmd.applicantId());
        return AdjustmentResp.from(adjustment);
    }

    /**
     * 调账审批（通过 / 拒绝；申请人不能审批自己的单）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AdjustmentResp approve(long tenantId, long shopId, long adjustmentId, long approverId,
                                  boolean approved, String approvalRemark) {
        AccountAdjustment adjustment = requireForUpdate(tenantId, shopId, adjustmentId);
        AdjustmentStatus target = approved ? AdjustmentStatus.APPROVED : AdjustmentStatus.REJECTED;
        if (approverId == adjustment.getApplicantId()) {
            throw new AccountBusinessException(AccountErrorCode.ADJUSTMENT_APPROVER_INVALID,
                    Map.of("adjustmentNo", String.valueOf(adjustment.getAdjustmentNo())));
        }
        adjustment.getStatus().assertCanTransitionTo(target);
        LocalDateTime now = LocalDateTime.now();
        adjustment.setApproverId(approverId);
        adjustment.setApprovedAt(now);
        adjustment.setApprovalRemark(approvalRemark);
        adjustment.setStatus(target);
        adjustmentRepository.update(adjustment);
        log.info("[ACCOUNT][ADJUSTMENT][AUDIT] 调账审批 adjustmentNo={} result={} approver={} applicant={}",
                adjustment.getAdjustmentNo(), target.code(), approverId, adjustment.getApplicantId());
        return AdjustmentResp.from(adjustment);
    }

    /**
     * 调账执行（仅已通过单；产生 ADJUSTMENT 交易并回填，终态后幂等返回）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AdjustmentResp execute(long tenantId, long shopId, long adjustmentId) {
        AccountAdjustment adjustment = requireForUpdate(tenantId, shopId, adjustmentId);
        if (adjustment.getStatus() == AdjustmentStatus.EXECUTED) {
            // 执行幂等：已执行直接返回
            log.info("[ACCOUNT][ADJUSTMENT] 执行幂等命中 adjustmentNo={} transactionId={}",
                    adjustment.getAdjustmentNo(), adjustment.getTransactionId());
            return AdjustmentResp.from(adjustment);
        }
        adjustment.getStatus().assertCanTransitionTo(AdjustmentStatus.EXECUTED);

        Account account = accountRepository.findByIdForUpdate(tenantId, shopId,
                adjustment.getAccountId())
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                        Map.of("accountId", String.valueOf(adjustment.getAccountId()))));
        LocalDateTime now = LocalDateTime.now();
        long amount = adjustment.getAmount();
        BalanceOp op;
        long availableDelta;
        long totalDelta;
        if (adjustment.getAdjustmentType() == AdjustmentType.INCREASE) {
            account.credit(amount, now);
            op = BalanceOp.CREDIT;
            availableDelta = amount;
            totalDelta = amount;
        } else {
            account.debit(amount, now);
            op = BalanceOp.DEBIT;
            availableDelta = -amount;
            totalDelta = -amount;
        }

        if (!accountRepository.applyBalanceChange(new BalanceChangeCommand(tenantId, shopId,
                account.getId(), op, amount, account.getVersion(), now))) {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_VERSION_CONFLICT,
                    Map.of("accountId", String.valueOf(account.getId())));
        }
        account.setVersion(account.getVersion() + 1);

        long txId = IdWorker.getId();
        AccountTransaction tx = AccountTransaction.builder()
                .id(txId)
                .tenantId(tenantId)
                .shopId(shopId)
                .accountId(account.getId())
                .transactionNo("TX" + txId)
                .transactionType(TransactionType.ADJUSTMENT)
                .amount(amount)
                .currency(account.getCurrency())
                .businessType("ADJUSTMENT")
                .businessNo(adjustment.getAdjustmentNo())
                .businessEventNo(adjustment.getAdjustmentNo())
                .status(TransactionStatus.SUCCESS)
                .remark(adjustment.getReasonCode() + ":" + adjustment.getReasonDesc())
                .occurredAt(now)
                .createdAt(now)
                .build();
        try {
            transactionRepository.save(tx);
        } catch (DuplicateKeyException e) {
            // uk_business_event 兜底：并发重复执行 → 回滚整单
            throw new AccountBusinessException(AccountErrorCode.ADJUSTMENT_STATUS_INVALID,
                    Map.of("adjustmentNo", String.valueOf(adjustment.getAdjustmentNo()),
                            "rule", "并发重复执行"));
        }
        ledgerWriter.append(account, tx, availableDelta, 0L);

        adjustment.setStatus(AdjustmentStatus.EXECUTED);
        adjustment.setTransactionId(tx.getId());
        adjustment.setExecutedAt(now);
        adjustmentRepository.update(adjustment);

        outboxWriter.write(OutboxMessage.EVENT_ACCOUNT_BALANCE_CHANGED,
                OutboxMessage.EVENT_ID_PREFIX_BALANCE_CHANGED + tx.getTransactionNo(),
                tenantId, shopId, account.getId(), account.getVersion(),
                AccountEventPayloads.balanceChanged(account, tx, availableDelta, 0L, totalDelta));
        log.info("[ACCOUNT][ADJUSTMENT] 调账执行 adjustmentNo={} txNo={} type={} amount={} version={}",
                adjustment.getAdjustmentNo(), tx.getTransactionNo(),
                adjustment.getAdjustmentType().code(), amount, account.getVersion());
        return AdjustmentResp.from(adjustment);
    }

    /**
     * 调整单列表（时间倒序，最多 100 条；先做归属校验）。
     */
    @Transactional(readOnly = true)
    public java.util.List<AdjustmentResp> listByAccount(long tenantId, long shopId, long accountId,
                                                        Integer status, Consumer<Account> ownershipCheck) {
        Account account = accountRepository.findById(tenantId, shopId, accountId)
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                        Map.of("accountId", String.valueOf(accountId))));
        ownershipCheck.accept(account);
        AdjustmentStatus statusFilter = status == null ? null : AdjustmentStatus.fromCode(status);
        return adjustmentRepository.listByAccount(tenantId, shopId, accountId, statusFilter, 100)
                .stream()
                .map(AdjustmentResp::from)
                .toList();
    }

    private AccountAdjustment requireForUpdate(long tenantId, long shopId, long adjustmentId) {
        return adjustmentRepository.findByIdForUpdate(tenantId, shopId, adjustmentId)
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.ADJUSTMENT_NOT_FOUND,
                        Map.of("adjustmentId", String.valueOf(adjustmentId))));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
