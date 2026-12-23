package com.kemall.account.account.controller;

import com.kemall.account.account.application.dto.FundCommand;
import com.kemall.account.account.application.dto.FundCommandResp;
import com.kemall.account.account.application.service.AccountFlowQueryAppService;
import com.kemall.account.account.application.service.AccountFundCommandAppService;
import com.kemall.account.account.application.service.AccountOpenAppService;
import com.kemall.account.account.application.service.AccountOperationQueryAppService;
import com.kemall.account.account.application.service.AccountQueryAppService;
import com.kemall.account.account.application.support.AccountOwnershipGuard;
import com.kemall.account.account.application.support.IdempotencyKeys;
import com.kemall.account.account.controller.dto.AccountOpenReq;
import com.kemall.account.account.controller.dto.AccountOperationResp;
import com.kemall.account.account.controller.dto.AccountPageResp;
import com.kemall.account.account.controller.dto.AccountResp;
import com.kemall.account.account.controller.dto.AccountTransactionPageResp;
import com.kemall.account.account.controller.dto.FundCmdReq;
import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountType;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消费者账户接口（开户 / 我的账户 / 详情）。
 *
 * <p>消费者访问令牌不携带租户上下文：{@code tenantId} 由调用方传入并校验（&gt;0）；
 * 归属主体固定为当前登录用户（ownerType=USER、ownerId=userId、shopId=0），
 * 详情强校验归属，越权按「账户不存在」处理。</p>
 */
@Tag(name = "消费者账户")
@RestController
@RequestMapping("/v1/account/consumer/accounts")
@RequiredArgsConstructor
public class ConsumerAccountController {

    private final AccountOpenAppService accountOpenAppService;

    private final AccountQueryAppService accountQueryAppService;

    private final AccountFlowQueryAppService accountFlowQueryAppService;

    private final AccountFundCommandAppService accountFundCommandAppService;

    private final AccountOperationQueryAppService accountOperationQueryAppService;

    @Operation(summary = "开立我的账户（同类型同币种已存在则幂等返回）")
    @PostMapping
    public Result<AccountResp> open(
            @Parameter(description = "租户 ID（由调用方传入）")
            @RequestParam long tenantId,
            @RequestBody AccountOpenReq req) {
        requireTenant(tenantId);
        long userId = UserContext.required().getUserId();
        return Result.success(accountOpenAppService.open(tenantId, 0L, AccountOwnerType.USER,
                userId, AccountType.fromCode(req.accountType()), req.currency()));
    }

    @Operation(summary = "我的账户分页")
    @GetMapping
    public Result<AccountPageResp> myAccounts(
            @Parameter(description = "租户 ID（由调用方传入）")
            @RequestParam long tenantId,
            @RequestParam(required = false) Integer accountType,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        requireTenant(tenantId);
        long userId = UserContext.required().getUserId();
        return Result.success(accountQueryAppService.consumerPage(tenantId, userId, accountType,
                status, page, size));
    }

    @Operation(summary = "我的账户详情（含余额）")
    @GetMapping("/{accountId}")
    public Result<AccountResp> detail(
            @Parameter(description = "租户 ID（由调用方传入）")
            @RequestParam long tenantId,
            @PathVariable long accountId) {
        requireTenant(tenantId);
        long userId = UserContext.required().getUserId();
        return Result.success(accountQueryAppService.consumerDetail(tenantId, accountId, userId));
    }

    private void requireTenant(long tenantId) {
        if (tenantId <= 0) {
            throw new BusinessException(ErrorCodes.TENANT_REQUIRED);
        }
    }

    @Operation(summary = "我的账户流水分页")
    @GetMapping("/{accountId}/transactions")
    public Result<AccountTransactionPageResp> transactions(
            @Parameter(description = "租户 ID（由调用方传入）")
            @RequestParam long tenantId,
            @PathVariable long accountId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        requireTenant(tenantId);
        long userId = UserContext.required().getUserId();
        return Result.success(accountFlowQueryAppService.consumerTransactions(tenantId, accountId,
                userId, page, size));
    }

    @Operation(summary = "充值入账（幂等：Idempotency-Key 必填）")
    @PostMapping("/{accountId}/recharge")
    public Result<FundCommandResp> recharge(
            @Parameter(description = "租户 ID（由调用方传入，仅作定位键，归属由强校验保证）")
            @RequestParam long tenantId,
            @PathVariable long accountId,
            @Parameter(description = "幂等键", required = true)
            @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
            @RequestBody FundCmdReq req) {
        requireTenant(tenantId);
        long userId = UserContext.required().getUserId();
        FundCommand cmd = new FundCommand(tenantId, 0L, accountId, req.amount(), req.currency(),
                req.businessType(), req.businessNo(), req.businessEventNo(), req.businessRefId(),
                req.remark(), idempotencyKey);
        return Result.success(accountFundCommandAppService.recharge(cmd,
                account -> AccountOwnershipGuard.requireConsumerOwned(account, userId)));
    }

    @Operation(summary = "按幂等键查资金操作结果（只读）")
    @GetMapping("/{accountId}/operations/{idempotencyKey}")
    public Result<AccountOperationResp> operation(
            @Parameter(description = "租户 ID（由调用方传入）")
            @RequestParam long tenantId,
            @PathVariable long accountId,
            @PathVariable String idempotencyKey) {
        requireTenant(tenantId);
        long userId = UserContext.required().getUserId();
        return Result.success(accountOperationQueryAppService.byKey(tenantId, 0L, accountId,
                idempotencyKey, account -> AccountOwnershipGuard.requireConsumerOwned(account, userId)));
    }
}
