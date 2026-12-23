package com.kemall.account.rpc;

import com.kemall.account.account.application.dto.FreezeSettleCommand;
import com.kemall.account.account.application.dto.FundCommand;
import com.kemall.account.account.application.dto.FundCommandResp;
import com.kemall.account.account.application.service.AccountFundCommandAppService;
import com.kemall.account.account.application.support.AccountOwnershipGuard;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOperation;
import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountType;
import com.kemall.account.account.domain.model.Money;
import com.kemall.account.account.domain.model.TransactionType;
import com.kemall.account.account.domain.repository.AccountOperationRepository;
import com.kemall.account.account.domain.repository.AccountRepository;
import com.kemall.account.api.rpc.AccountFundRpcService;
import com.kemall.account.api.rpc.dto.FundCaptureRpcRequest;
import com.kemall.account.api.rpc.dto.FundFreezeRpcRequest;
import com.kemall.account.api.rpc.dto.FundOperationQueryRpcRequest;
import com.kemall.account.api.rpc.dto.FundOperationRpcResult;
import com.kemall.account.api.rpc.dto.FundRefundRpcRequest;
import com.kemall.account.api.rpc.dto.FundReleaseRpcRequest;
import com.kemall.account.api.rpc.dto.FundRpcResult;
import com.kemall.common.security.context.UserContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.Map;
import java.util.function.Consumer;

/**
 * 账户资金命令 RPC Provider（pay 服务余额支付通道）。
 *
 * <p>信任边界（与 HTTP 侧 {@code AccountOwnershipGuard} 同一模型）：</p>
 * <ul>
 *   <li>调用方令牌经 Dubbo attachment 透传，由 common-security 的 Provider 过滤器
 *       验签并重建上下文；<b>消费者账户一律按令牌 userId 定位与校验归属</b>；</li>
 *   <li>请求中的 tenantId 仅作定位键（消费者令牌为平台级身份，无租户上下文）；
 *       accountId 即便伪造也会被归属校验拒绝，一律按账户不存在（53011）处理；</li>
 *   <li>令牌缺失（RPC_CALLER_REQUIRED 53030）不映射为业务失败，而是向调用方抛出——
 *       调用方按「结果未知」收敛，避免把认证故障误判为支付失败。</li>
 * </ul>
 *
 * <p>结果语义：业务异常（余额不足 53017、状态冲突等）映射为 {@code success=false}
 * 的结构化失败；本方法不跨服务抛业务异常。</p>
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class AccountFundRpcServiceImpl implements AccountFundRpcService {

    /** 消费者用户账户维度：非店铺维度 shopId 固定为 0 */
    private static final long SHOP_ID_CONSUMER = 0L;

    /** 余额支付业务类型缺省值 */
    private static final String BUSINESS_TYPE_PAYMENT = "PAYMENT";

    /** 退款入账业务类型 */
    private static final String BUSINESS_TYPE_REFUND = "REFUND";

    private final AccountFundCommandAppService fundCommandAppService;

    private final AccountRepository accountRepository;

    private final AccountOperationRepository operationRepository;

    // ------------------------------------------------------------------
    // 冻结 / 核销 / 解冻 / 退款
    // ------------------------------------------------------------------

    @Override
    public FundRpcResult freeze(FundFreezeRpcRequest request) {
        try {
            if (request == null || isBlank(request.getRequestNo()) || request.getTenantId() == null
                    || request.getTenantId() <= 0 || request.getAmount() == null || request.getAmount() <= 0
                    || isBlank(request.getBusinessNo())) {
                throw new AccountBusinessException(AccountErrorCode.FUND_BUSINESS_REQUIRED);
            }
            String currency = Money.normalizeCurrency(request.getCurrency());
            long userId = requireCallerUserId();
            Account account = locateConsumerBalanceAccount(request.getTenantId(), userId, currency);

            FundCommand cmd = new FundCommand(request.getTenantId(), SHOP_ID_CONSUMER, account.getId(),
                    request.getAmount(), account.getCurrency(),
                    blankToDefault(request.getBusinessType(), BUSINESS_TYPE_PAYMENT),
                    request.getBusinessNo(), request.getRequestNo(),
                    null, null, request.getRequestNo());
            FundCommandResp resp = fundCommandAppService.freeze(cmd, consumerOwned(userId));
            log.info("[ACCOUNT][RPC] freeze 成功 requestNo={} businessNo={} freezeNo={} txNo={}",
                    request.getRequestNo(), request.getBusinessNo(), resp.freezeNo(), resp.transactionNo());
            return toResult(resp);
        } catch (AccountBusinessException e) {
            return businessOutcome(e);
        }
    }

    @Override
    public FundRpcResult captureFreeze(FundCaptureRpcRequest request) {
        try {
            if (request == null || isBlank(request.getRequestNo()) || request.getTenantId() == null
                    || request.getTenantId() <= 0 || request.getAccountId() == null || request.getAccountId() <= 0
                    || isBlank(request.getBusinessNo())) {
                throw new AccountBusinessException(AccountErrorCode.FUND_BUSINESS_REQUIRED);
            }
            long userId = requireCallerUserId();
            Account account = locateById(request.getTenantId(), request.getAccountId());
            FreezeSettleCommand cmd = new FreezeSettleCommand(request.getTenantId(), SHOP_ID_CONSUMER,
                    account.getId(), blankToDefault(request.getBusinessType(), BUSINESS_TYPE_PAYMENT),
                    request.getBusinessNo(), null, null, request.getRequestNo());
            FundCommandResp resp = fundCommandAppService.captureFreeze(cmd, consumerOwned(userId));
            log.info("[ACCOUNT][RPC] captureFreeze 成功 requestNo={} businessNo={} txNo={}",
                    request.getRequestNo(), request.getBusinessNo(), resp.transactionNo());
            return toResult(resp);
        } catch (AccountBusinessException e) {
            return businessOutcome(e);
        }
    }

    @Override
    public FundRpcResult releaseFreeze(FundReleaseRpcRequest request) {
        try {
            if (request == null || isBlank(request.getRequestNo()) || request.getTenantId() == null
                    || request.getTenantId() <= 0 || request.getAccountId() == null || request.getAccountId() <= 0
                    || isBlank(request.getBusinessNo())) {
                throw new AccountBusinessException(AccountErrorCode.FUND_BUSINESS_REQUIRED);
            }
            long userId = requireCallerUserId();
            Account account = locateById(request.getTenantId(), request.getAccountId());
            FreezeSettleCommand cmd = new FreezeSettleCommand(request.getTenantId(), SHOP_ID_CONSUMER,
                    account.getId(), blankToDefault(request.getBusinessType(), BUSINESS_TYPE_PAYMENT),
                    request.getBusinessNo(), null, null, request.getRequestNo());
            FundCommandResp resp = fundCommandAppService.releaseFreeze(cmd, consumerOwned(userId));
            log.info("[ACCOUNT][RPC] releaseFreeze 成功 requestNo={} businessNo={} txNo={}",
                    request.getRequestNo(), request.getBusinessNo(), resp.transactionNo());
            return toResult(resp);
        } catch (AccountBusinessException e) {
            return businessOutcome(e);
        }
    }

    @Override
    public FundRpcResult refund(FundRefundRpcRequest request) {
        try {
            if (request == null || isBlank(request.getRequestNo()) || request.getTenantId() == null
                    || request.getTenantId() <= 0 || request.getAccountId() == null || request.getAccountId() <= 0
                    || request.getAmount() == null || request.getAmount() <= 0
                    || isBlank(request.getBusinessNo())) {
                throw new AccountBusinessException(AccountErrorCode.FUND_BUSINESS_REQUIRED);
            }
            long userId = requireCallerUserId();
            Account account = locateById(request.getTenantId(), request.getAccountId());
            // businessEventNo 同取退款单号：同账户同类型下唯一，支持多次部分退款
            FundCommand cmd = new FundCommand(request.getTenantId(), SHOP_ID_CONSUMER, account.getId(),
                    request.getAmount(), account.getCurrency(), BUSINESS_TYPE_REFUND,
                    request.getBusinessNo(), request.getBusinessNo(),
                    null, null, request.getRequestNo());
            FundCommandResp resp = fundCommandAppService.refund(cmd, consumerOwned(userId));
            log.info("[ACCOUNT][RPC] refund 成功 requestNo={} businessNo={} txNo={}",
                    request.getRequestNo(), request.getBusinessNo(), resp.transactionNo());
            return toResult(resp);
        } catch (AccountBusinessException e) {
            return businessOutcome(e);
        }
    }

    // ------------------------------------------------------------------
    // 操作结果查询（结果未知收敛入口）
    // ------------------------------------------------------------------

    @Override
    public FundOperationRpcResult queryOperation(FundOperationQueryRpcRequest request) {
        FundOperationRpcResult result = new FundOperationRpcResult();
        if (request == null || request.getTenantId() == null || request.getTenantId() <= 0
                || request.getAccountId() == null || request.getAccountId() <= 0
                || isBlank(request.getRequestNo()) || isBlank(request.getOperationType())) {
            // 参数不完整按「未找到」返回，调用方保持未知语义继续收敛
            return result;
        }
        long userId = requireCallerUserId();
        Account account = locateById(request.getTenantId(), request.getAccountId());
        AccountOwnershipGuard.requireConsumerOwned(account, userId);
        TransactionType operationType = parseOperationType(request.getOperationType());
        AccountOperation operation = operationRepository.findLatestByKey(request.getTenantId(),
                SHOP_ID_CONSUMER, account.getId(), request.getRequestNo().trim())
                .filter(op -> op.getOperationType() == operationType)
                .orElse(null);
        if (operation == null) {
            return result;
        }
        result.setStatus(operation.getStatus().name());
        result.setResultPayload(operation.getResultPayload());
        return result;
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /**
     * 业务异常 → 结构化失败；认证上下文缺失保持抛出（调用方按结果未知收敛）。
     */
    private FundRpcResult businessOutcome(AccountBusinessException e) {
        if (AccountErrorCode.RPC_CALLER_REQUIRED.getCode().equals(e.getCode())) {
            throw e;
        }
        log.warn("[ACCOUNT][RPC] 资金命令业务失败 code={} message={}", e.getCode(), e.getMessage());
        return FundRpcResult.failed(String.valueOf(e.getCode()), e.getMessage());
    }

    /**
     * 调用方用户 ID（令牌经透传在 Provider 侧重建；缺失按 53030 抛出）。
     */
    private long requireCallerUserId() {
        Long userId = UserContext.currentUserId();
        if (userId == null || userId <= 0) {
            throw new AccountBusinessException(AccountErrorCode.RPC_CALLER_REQUIRED);
        }
        return userId;
    }

    /**
     * 按归属定位消费者余额账户（uk_account_owner：tenant + shop=0 + USER + userId + BALANCE + currency）。
     */
    private Account locateConsumerBalanceAccount(long tenantId, long userId, String currency) {
        return accountRepository.findByOwner(tenantId, SHOP_ID_CONSUMER, AccountOwnerType.USER,
                        userId, AccountType.BALANCE, currency)
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                        Map.of("ownerType", AccountOwnerType.USER.name(), "ownerId", String.valueOf(userId))));
    }

    /**
     * 按 ID 定位账户（归属由 ownershipCheck 强校验；越权按不存在处理）。
     */
    private Account locateById(long tenantId, long accountId) {
        return accountRepository.findById(tenantId, SHOP_ID_CONSUMER, accountId)
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                        Map.of("accountId", String.valueOf(accountId))));
    }

    private Consumer<Account> consumerOwned(long userId) {
        return account -> AccountOwnershipGuard.requireConsumerOwned(account, userId);
    }

    private TransactionType parseOperationType(String operationType) {
        try {
            return TransactionType.valueOf(operationType.trim());
        } catch (IllegalArgumentException e) {
            throw new AccountBusinessException(AccountErrorCode.TRANSACTION_TYPE_INVALID,
                    Map.of("operationType", operationType));
        }
    }

    private String blankToDefault(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private FundRpcResult toResult(FundCommandResp resp) {
        FundRpcResult result = FundRpcResult.success();
        result.setAccountId(resp.accountId());
        result.setAccountNo(resp.accountNo());
        result.setFreezeNo(resp.freezeNo());
        result.setTransactionNo(resp.transactionNo());
        result.setAvailableBalance(resp.availableBalance());
        result.setFrozenBalance(resp.frozenBalance());
        result.setTotalBalance(resp.totalBalance());
        result.setVersion(resp.version());
        return result;
    }
}
