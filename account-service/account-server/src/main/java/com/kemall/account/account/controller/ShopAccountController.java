package com.kemall.account.account.controller;

import com.kemall.account.account.application.dto.AdjustmentResp;
import com.kemall.account.account.application.dto.ApplyAdjustmentCommand;
import com.kemall.account.account.application.dto.FreezeSettleCommand;
import com.kemall.account.account.application.dto.FundCommand;
import com.kemall.account.account.application.dto.FundCommandResp;
import com.kemall.account.account.application.service.AccountAdjustmentAppService;
import com.kemall.account.account.application.service.AccountFlowQueryAppService;
import com.kemall.account.account.application.service.AccountFundCommandAppService;
import com.kemall.account.account.application.service.AccountManagementAppService;
import com.kemall.account.account.application.service.AccountOpenAppService;
import com.kemall.account.account.application.service.AccountOperationQueryAppService;
import com.kemall.account.account.application.service.AccountQueryAppService;
import com.kemall.account.account.application.support.AccountOwnershipGuard;
import com.kemall.account.account.application.support.IdempotencyKeys;
import com.kemall.account.account.controller.dto.AccountLedgerPageResp;
import com.kemall.account.account.controller.dto.AccountOperationResp;
import com.kemall.account.account.controller.dto.AccountPageResp;
import com.kemall.account.account.controller.dto.AccountResp;
import com.kemall.account.account.controller.dto.AccountTransactionPageResp;
import com.kemall.account.account.controller.dto.AccountTransactionResp;
import com.kemall.account.account.controller.dto.AdjustmentApplyReq;
import com.kemall.account.account.controller.dto.FreezeSettleReq;
import com.kemall.account.account.controller.dto.FundCmdReq;
import com.kemall.account.account.controller.dto.ShopAccountOpenReq;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountType;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.ShopScope;
import com.kemall.common.security.context.UserContext;
import com.kemall.common.security.context.WorkspaceContexts;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 店铺账户接口（开户 / 列表 / 详情 / 状态管理）。
 *
 * <p>作用域固定取店铺上下文（tenantId + shopId）。店铺端可开立店铺账户
 * （ownerType=SHOP，ownerId=当前店铺）或店铺内用户账户（ownerType=USER + 传入 ownerId）。</p>
 */
@Tag(name = "店铺账户")
@RestController
@RequestMapping("/v1/account/shop/accounts")
@RequiredArgsConstructor
public class ShopAccountController {

    private final AccountOpenAppService accountOpenAppService;

    private final AccountQueryAppService accountQueryAppService;

    private final AccountManagementAppService accountManagementAppService;

    private final AccountFlowQueryAppService accountFlowQueryAppService;

    private final AccountFundCommandAppService accountFundCommandAppService;

    private final AccountAdjustmentAppService accountAdjustmentAppService;

    private final AccountOperationQueryAppService accountOperationQueryAppService;

    @Operation(summary = "开户（店铺账户 / 店铺内用户账户，已存在则幂等返回）")
    @PreAuthorize("hasAuthority('account:shop:account:open')")
    @PostMapping
    public Result<AccountResp> open(@RequestBody ShopAccountOpenReq req) {
        ShopScope scope = WorkspaceContexts.requireShop();
        AccountOwnerType ownerType = req.ownerType() == null
                ? AccountOwnerType.SHOP : AccountOwnerType.fromCode(req.ownerType());
        long ownerId;
        if (ownerType == AccountOwnerType.SHOP) {
            ownerId = scope.shopId();
        } else if (ownerType == AccountOwnerType.USER) {
            if (req.ownerId() == null || req.ownerId() <= 0) {
                throw new AccountBusinessException(AccountErrorCode.ACCOUNT_OWNER_TYPE_INVALID,
                        Map.of("rule", "ownerId required for USER account"));
            }
            ownerId = req.ownerId();
        } else {
            throw new AccountBusinessException(AccountErrorCode.ACCOUNT_OWNER_TYPE_INVALID,
                    Map.of("ownerType", String.valueOf(ownerType.code())));
        }
        return Result.success(accountOpenAppService.open(scope.tenantId(), scope.shopId(), ownerType,
                ownerId, AccountType.fromCode(req.accountType()), req.currency()));
    }

    @Operation(summary = "本店铺账户分页")
    @PreAuthorize("hasAuthority('account:shop:account:query')")
    @GetMapping
    public Result<AccountPageResp> list(
            @RequestParam(required = false) Integer ownerType,
            @RequestParam(required = false) Long ownerId,
            @RequestParam(required = false) Integer accountType,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountQueryAppService.shopPage(scope.tenantId(), scope.shopId(),
                ownerId, ownerType, accountType, status, page, size));
    }

    @Operation(summary = "账户详情（含余额）")
    @PreAuthorize("hasAuthority('account:shop:account:query')")
    @GetMapping("/{accountId}")
    public Result<AccountResp> detail(@PathVariable long accountId) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountQueryAppService.shopDetail(scope.tenantId(), scope.shopId(),
                accountId));
    }

    @Operation(summary = "按账户号查询详情")
    @PreAuthorize("hasAuthority('account:shop:account:query')")
    @GetMapping("/no/{accountNo}")
    public Result<AccountResp> detailByNo(@PathVariable String accountNo) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountQueryAppService.shopDetailByNo(scope.tenantId(),
                scope.shopId(), accountNo));
    }

    @Operation(summary = "冻结账户（正常 → 冻结）")
    @PreAuthorize("hasAuthority('account:shop:account:manage')")
    @PostMapping("/{accountId}/freeze")
    public Result<AccountResp> freeze(@PathVariable long accountId) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountManagementAppService.freeze(scope.tenantId(), scope.shopId(),
                accountId, UserContext.currentUserId()));
    }

    @Operation(summary = "解冻账户（冻结 → 正常）")
    @PreAuthorize("hasAuthority('account:shop:account:manage')")
    @PostMapping("/{accountId}/unfreeze")
    public Result<AccountResp> unfreeze(@PathVariable long accountId) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountManagementAppService.unfreeze(scope.tenantId(),
                scope.shopId(), accountId, UserContext.currentUserId()));
    }

    @Operation(summary = "关闭账户（终态，要求余额为零）")
    @PreAuthorize("hasAuthority('account:shop:account:manage')")
    @PostMapping("/{accountId}/close")
    public Result<AccountResp> close(@PathVariable long accountId) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountManagementAppService.close(scope.tenantId(), scope.shopId(),
                accountId, UserContext.currentUserId()));
    }

    @Operation(summary = "账户流水分页")
    @PreAuthorize("hasAuthority('account:shop:account:query')")
    @GetMapping("/{accountId}/transactions")
    public Result<AccountTransactionPageResp> transactions(@PathVariable long accountId,
                                                          @RequestParam(required = false) Integer page,
                                                          @RequestParam(required = false) Integer size) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountFlowQueryAppService.shopTransactions(scope.tenantId(),
                scope.shopId(), accountId, page, size));
    }

    @Operation(summary = "账户账本分页（余额快照）")
    @PreAuthorize("hasAuthority('account:shop:account:query')")
    @GetMapping("/{accountId}/ledger")
    public Result<AccountLedgerPageResp> ledger(@PathVariable long accountId,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer size) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountFlowQueryAppService.shopLedger(scope.tenantId(),
                scope.shopId(), accountId, page, size));
    }

    @Operation(summary = "按交易号查流水")
    @PreAuthorize("hasAuthority('account:shop:account:query')")
    @GetMapping("/transactions/{transactionNo}")
    public Result<AccountTransactionResp> transactionByNo(@PathVariable String transactionNo) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountFlowQueryAppService.byTransactionNo(scope.tenantId(),
                scope.shopId(), transactionNo));
    }

    @Operation(summary = "按业务单号查流水（业务类型 + 业务单号）")
    @PreAuthorize("hasAuthority('account:shop:account:query')")
    @GetMapping("/transactions/by-business")
    public Result<List<AccountTransactionResp>> transactionsByBusiness(
            @RequestParam String businessType,
            @RequestParam String businessNo) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountFlowQueryAppService.byBusinessNo(scope.tenantId(),
                scope.shopId(), businessType, businessNo));
    }

    // ------------------------------------------------------------------
    // 资金命令（作用域取自令牌店铺工作空间；幂等键走 Idempotency-Key 头）
    // ------------------------------------------------------------------

    @Operation(summary = "余额扣款（仅正常账户，禁止负余额）")
    @PreAuthorize("hasAuthority('account:shop:account:manage')")
    @PostMapping("/{accountId}/debit")
    public Result<FundCommandResp> debit(@PathVariable long accountId,
                                         @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                         @RequestBody FundCmdReq req) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountFundCommandAppService.debit(toFundCommand(scope, accountId, req,
                idempotencyKey), this::requireShopScoped));
    }

    @Operation(summary = "余额冻结（同业务单唯一在途冻结）")
    @PreAuthorize("hasAuthority('account:shop:account:manage')")
    @PostMapping("/{accountId}/freeze/balance")
    public Result<FundCommandResp> freezeBalance(@PathVariable long accountId,
                                          @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                          @RequestBody FundCmdReq req) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountFundCommandAppService.freeze(toFundCommand(scope, accountId, req,
                idempotencyKey), this::requireShopScoped));
    }

    @Operation(summary = "退款入账（幂等）")
    @PreAuthorize("hasAuthority('account:shop:account:manage')")
    @PostMapping("/{accountId}/refund")
    public Result<FundCommandResp> refund(@PathVariable long accountId,
                                          @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                          @RequestBody FundCmdReq req) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountFundCommandAppService.refund(toFundCommand(scope, accountId, req,
                idempotencyKey), this::requireShopScoped));
    }

    @Operation(summary = "冻结资金核销（V1 全额）")
    @PreAuthorize("hasAuthority('account:shop:account:manage')")
    @PostMapping("/{accountId}/freeze/capture")
    public Result<FundCommandResp> capture(@PathVariable long accountId,
                                           @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                           @RequestBody FreezeSettleReq req) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountFundCommandAppService.captureFreeze(toSettleCommand(scope,
                accountId, req, idempotencyKey), this::requireShopScoped));
    }

    @Operation(summary = "冻结资金解冻（V1 全额）")
    @PreAuthorize("hasAuthority('account:shop:account:manage')")
    @PostMapping("/{accountId}/freeze/release")
    public Result<FundCommandResp> release(@PathVariable long accountId,
                                           @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                           @RequestBody FreezeSettleReq req) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountFundCommandAppService.releaseFreeze(toSettleCommand(scope,
                accountId, req, idempotencyKey), this::requireShopScoped));
    }

    @Operation(summary = "按幂等键查资金操作结果（只读）")
    @PreAuthorize("hasAuthority('account:shop:account:query')")
    @GetMapping("/{accountId}/operations/{idempotencyKey}")
    public Result<AccountOperationResp> operation(@PathVariable long accountId,
                                                  @PathVariable String idempotencyKey) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountOperationQueryAppService.byKey(scope.tenantId(), scope.shopId(),
                accountId, idempotencyKey, this::requireShopScoped));
    }

    // ------------------------------------------------------------------
    // 调账申请与列表（审批/执行在平台端）
    // ------------------------------------------------------------------

    @Operation(summary = "调账申请（建单待审批，不产生资金变动）")
    @PreAuthorize("hasAuthority('account:shop:adjustment:apply')")
    @PostMapping("/{accountId}/adjustments")
    public Result<AdjustmentResp> applyAdjustment(@PathVariable long accountId,
                                                  @RequestBody AdjustmentApplyReq req) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountAdjustmentAppService.apply(
                new ApplyAdjustmentCommand(scope.tenantId(), scope.shopId(), accountId,
                        req.adjustmentType(), req.amount(), req.reasonCode(), req.reasonDesc(),
                        UserContext.currentUserId()),
                this::requireShopScoped));
    }

    @Operation(summary = "调整单列表（时间倒序，最多 100 条）")
    @PreAuthorize("hasAuthority('account:shop:account:query')")
    @GetMapping("/{accountId}/adjustments")
    public Result<List<AdjustmentResp>> adjustments(@PathVariable long accountId,
                                                    @RequestParam(required = false) Integer status) {
        ShopScope scope = WorkspaceContexts.requireShop();
        return Result.success(accountAdjustmentAppService.listByAccount(scope.tenantId(),
                scope.shopId(), accountId, status, this::requireShopScoped));
    }

    private void requireShopScoped(Account account) {
        ShopScope scope = WorkspaceContexts.requireShop();
        AccountOwnershipGuard.requireShopScoped(account, scope.tenantId(), scope.shopId());
    }

    private FundCommand toFundCommand(ShopScope scope, long accountId, FundCmdReq req,
                                      String idempotencyKey) {
        return new FundCommand(scope.tenantId(), scope.shopId(), accountId, req.amount(),
                req.currency(), req.businessType(), req.businessNo(), req.businessEventNo(),
                req.businessRefId(), req.remark(), idempotencyKey);
    }

    private FreezeSettleCommand toSettleCommand(ShopScope scope, long accountId, FreezeSettleReq req,
                                                String idempotencyKey) {
        return new FreezeSettleCommand(scope.tenantId(), scope.shopId(), accountId,
                req.businessType(), req.businessNo(), req.businessEventNo(), req.remark(),
                idempotencyKey);
    }
}
