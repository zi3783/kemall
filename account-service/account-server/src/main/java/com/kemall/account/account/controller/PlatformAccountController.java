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
import com.kemall.account.account.controller.dto.AccountOpenReq;
import com.kemall.account.account.controller.dto.AccountOperationResp;
import com.kemall.account.account.controller.dto.AccountPageResp;
import com.kemall.account.account.controller.dto.AccountResp;
import com.kemall.account.account.controller.dto.AccountTransactionPageResp;
import com.kemall.account.account.controller.dto.AdjustmentApproveReq;
import com.kemall.account.account.controller.dto.FreezeSettleReq;
import com.kemall.account.account.controller.dto.FundCmdReq;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountType;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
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

/**
 * 平台账户接口（开户 / 跨租户列表 / 详情 / 状态管理）。
 *
 * <p>平台账户固定 tenantId=0、shopId=0、ownerType=PLATFORM、ownerId=0；
 * 列表可按租户/店铺筛选，详情与状态管理须显式传入目标账户的 tenantId 与 shopId。</p>
 */
@Tag(name = "平台账户")
@RestController
@RequestMapping("/v1/account/platform/accounts")
@RequiredArgsConstructor
public class PlatformAccountController {

    private final AccountOpenAppService accountOpenAppService;

    private final AccountQueryAppService accountQueryAppService;

    private final AccountManagementAppService accountManagementAppService;

    private final AccountFlowQueryAppService accountFlowQueryAppService;

    private final AccountFundCommandAppService accountFundCommandAppService;

    private final AccountAdjustmentAppService accountAdjustmentAppService;

    private final AccountOperationQueryAppService accountOperationQueryAppService;

    @Operation(summary = "开立平台账户（已存在则幂等返回）")
    @PreAuthorize("hasAuthority('account:platform:account:open')")
    @PostMapping
    public Result<AccountResp> open(@RequestBody AccountOpenReq req) {
        return Result.success(accountOpenAppService.open(0L, 0L, AccountOwnerType.PLATFORM, 0L,
                AccountType.fromCode(req.accountType()), req.currency()));
    }

    @Operation(summary = "平台账户分页（可按租户/店铺/归属/状态筛选）")
    @PreAuthorize("hasAuthority('account:platform:account:query')")
    @GetMapping
    public Result<AccountPageResp> list(@RequestParam(required = false) Long tenantId,
                                        @RequestParam(required = false) Long shopId,
                                        @RequestParam(required = false) Integer ownerType,
                                        @RequestParam(required = false) Long ownerId,
                                        @RequestParam(required = false) Integer accountType,
                                        @RequestParam(required = false) Integer status,
                                        @RequestParam(required = false) Integer page,
                                        @RequestParam(required = false) Integer size) {
        return Result.success(accountQueryAppService.platformPage(tenantId, shopId, ownerId,
                ownerType, accountType, status, page, size));
    }

    @Operation(summary = "账户详情（含余额）")
    @PreAuthorize("hasAuthority('account:platform:account:query')")
    @GetMapping("/{accountId}")
    public Result<AccountResp> detail(@PathVariable long accountId,
                                      @RequestParam long tenantId,
                                      @RequestParam(defaultValue = "0") long shopId) {
        return Result.success(accountQueryAppService.platformDetail(tenantId, shopId, accountId));
    }

    @Operation(summary = "冻结账户（正常 → 冻结）")
    @PreAuthorize("hasAuthority('account:platform:account:manage')")
    @PostMapping("/{accountId}/freeze")
    public Result<AccountResp> freeze(@PathVariable long accountId,
                                      @RequestParam long tenantId,
                                      @RequestParam(defaultValue = "0") long shopId) {
        return Result.success(accountManagementAppService.freeze(tenantId, shopId, accountId,
                UserContext.currentUserId()));
    }

    @Operation(summary = "解冻账户（冻结 → 正常）")
    @PreAuthorize("hasAuthority('account:platform:account:manage')")
    @PostMapping("/{accountId}/unfreeze")
    public Result<AccountResp> unfreeze(@PathVariable long accountId,
                                        @RequestParam long tenantId,
                                        @RequestParam(defaultValue = "0") long shopId) {
        return Result.success(accountManagementAppService.unfreeze(tenantId, shopId, accountId,
                UserContext.currentUserId()));
    }

    @Operation(summary = "关闭账户（终态，要求余额为零）")
    @PreAuthorize("hasAuthority('account:platform:account:manage')")
    @PostMapping("/{accountId}/close")
    public Result<AccountResp> close(@PathVariable long accountId,
                                     @RequestParam long tenantId,
                                     @RequestParam(defaultValue = "0") long shopId) {
        return Result.success(accountManagementAppService.close(tenantId, shopId, accountId,
                UserContext.currentUserId()));
    }

    @Operation(summary = "账户流水分页")
    @PreAuthorize("hasAuthority('account:platform:account:query')")
    @GetMapping("/{accountId}/transactions")
    public Result<AccountTransactionPageResp> transactions(@PathVariable long accountId,
                                                          @RequestParam long tenantId,
                                                          @RequestParam(defaultValue = "0") long shopId,
                                                          @RequestParam(required = false) Integer page,
                                                          @RequestParam(required = false) Integer size) {
        return Result.success(accountFlowQueryAppService.platformTransactions(tenantId, shopId,
                accountId, page, size));
    }

    @Operation(summary = "账户账本分页（余额快照）")
    @PreAuthorize("hasAuthority('account:platform:account:query')")
    @GetMapping("/{accountId}/ledger")
    public Result<AccountLedgerPageResp> ledger(@PathVariable long accountId,
                                                @RequestParam long tenantId,
                                                @RequestParam(defaultValue = "0") long shopId,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer size) {
        return Result.success(accountFlowQueryAppService.platformLedger(tenantId, shopId,
                accountId, page, size));
    }

    // ------------------------------------------------------------------
    // 资金命令（tenantId/shopId 显式传参定位目标账户；幂等键走 Idempotency-Key 头）
    // ------------------------------------------------------------------

    @Operation(summary = "充值入账（幂等）")
    @PreAuthorize("hasAuthority('account:platform:account:manage')")
    @PostMapping("/{accountId}/recharge")
    public Result<FundCommandResp> recharge(@PathVariable long accountId,
                                            @RequestParam long tenantId,
                                            @RequestParam(defaultValue = "0") long shopId,
                                            @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                            @RequestBody FundCmdReq req) {
        return Result.success(accountFundCommandAppService.recharge(
                toFundCommand(tenantId, shopId, accountId, req, idempotencyKey),
                account -> requireScoped(account, tenantId)));
    }

    @Operation(summary = "余额扣款（仅正常账户）")
    @PreAuthorize("hasAuthority('account:platform:account:manage')")
    @PostMapping("/{accountId}/debit")
    public Result<FundCommandResp> debit(@PathVariable long accountId,
                                         @RequestParam long tenantId,
                                         @RequestParam(defaultValue = "0") long shopId,
                                         @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                         @RequestBody FundCmdReq req) {
        return Result.success(accountFundCommandAppService.debit(
                toFundCommand(tenantId, shopId, accountId, req, idempotencyKey),
                account -> requireScoped(account, tenantId)));
    }

    @Operation(summary = "余额冻结（同业务单唯一在途冻结）")
    @PreAuthorize("hasAuthority('account:platform:account:manage')")
    @PostMapping("/{accountId}/freeze/balance")
    public Result<FundCommandResp> freezeBalance(@PathVariable long accountId,
                                          @RequestParam long tenantId,
                                          @RequestParam(defaultValue = "0") long shopId,
                                          @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                          @RequestBody FundCmdReq req) {
        return Result.success(accountFundCommandAppService.freeze(
                toFundCommand(tenantId, shopId, accountId, req, idempotencyKey),
                account -> requireScoped(account, tenantId)));
    }

    @Operation(summary = "退款入账（幂等）")
    @PreAuthorize("hasAuthority('account:platform:account:manage')")
    @PostMapping("/{accountId}/refund")
    public Result<FundCommandResp> refund(@PathVariable long accountId,
                                          @RequestParam long tenantId,
                                          @RequestParam(defaultValue = "0") long shopId,
                                          @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                          @RequestBody FundCmdReq req) {
        return Result.success(accountFundCommandAppService.refund(
                toFundCommand(tenantId, shopId, accountId, req, idempotencyKey),
                account -> requireScoped(account, tenantId)));
    }

    @Operation(summary = "冻结资金核销（V1 全额）")
    @PreAuthorize("hasAuthority('account:platform:account:manage')")
    @PostMapping("/{accountId}/freeze/capture")
    public Result<FundCommandResp> capture(@PathVariable long accountId,
                                           @RequestParam long tenantId,
                                           @RequestParam(defaultValue = "0") long shopId,
                                           @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                           @RequestBody FreezeSettleReq req) {
        return Result.success(accountFundCommandAppService.captureFreeze(
                new FreezeSettleCommand(tenantId, shopId, accountId, req.businessType(),
                        req.businessNo(), req.businessEventNo(), req.remark(), idempotencyKey),
                account -> requireScoped(account, tenantId)));
    }

    @Operation(summary = "冻结资金解冻（V1 全额）")
    @PreAuthorize("hasAuthority('account:platform:account:manage')")
    @PostMapping("/{accountId}/freeze/release")
    public Result<FundCommandResp> release(@PathVariable long accountId,
                                           @RequestParam long tenantId,
                                           @RequestParam(defaultValue = "0") long shopId,
                                           @RequestHeader(value = IdempotencyKeys.HEADER, required = false) String idempotencyKey,
                                           @RequestBody FreezeSettleReq req) {
        return Result.success(accountFundCommandAppService.releaseFreeze(
                new FreezeSettleCommand(tenantId, shopId, accountId, req.businessType(),
                        req.businessNo(), req.businessEventNo(), req.remark(), idempotencyKey),
                account -> requireScoped(account, tenantId)));
    }

    @Operation(summary = "按幂等键查资金操作结果（只读）")
    @PreAuthorize("hasAuthority('account:platform:account:query')")
    @GetMapping("/{accountId}/operations/{idempotencyKey}")
    public Result<AccountOperationResp> operation(@PathVariable long accountId,
                                                  @RequestParam long tenantId,
                                                  @RequestParam(defaultValue = "0") long shopId,
                                                  @PathVariable String idempotencyKey) {
        return Result.success(accountOperationQueryAppService.byKey(tenantId, shopId, accountId,
                idempotencyKey, account -> requireScoped(account, tenantId)));
    }

    // ------------------------------------------------------------------
    // 调账审批 / 执行（仅平台）
    // ------------------------------------------------------------------

    @Operation(summary = "调账审批（通过/拒绝；申请人不能审批自己的单）")
    @PreAuthorize("hasAuthority('account:platform:adjustment:approve')")
    @PostMapping("/adjustments/{adjustmentId}/approve")
    public Result<AdjustmentResp> approve(@PathVariable long adjustmentId,
                                          @RequestParam long tenantId,
                                          @RequestParam(defaultValue = "0") long shopId,
                                          @RequestBody AdjustmentApproveReq req) {
        return Result.success(accountAdjustmentAppService.approve(tenantId, shopId, adjustmentId,
                UserContext.required().getUserId(), req.approved(), req.approvalRemark()));
    }

    @Operation(summary = "调账执行（仅已通过单；产生 ADJUSTMENT 交易，终态后幂等返回）")
    @PreAuthorize("hasAuthority('account:platform:adjustment:execute')")
    @PostMapping("/adjustments/{adjustmentId}/execute")
    public Result<AdjustmentResp> execute(@PathVariable long adjustmentId,
                                          @RequestParam long tenantId,
                                          @RequestParam(defaultValue = "0") long shopId) {
        return Result.success(accountAdjustmentAppService.execute(tenantId, shopId, adjustmentId));
    }

    @Operation(summary = "调整单列表（时间倒序，最多 100 条）")
    @PreAuthorize("hasAuthority('account:platform:account:query')")
    @GetMapping("/{accountId}/adjustments")
    public Result<java.util.List<AdjustmentResp>> adjustments(@PathVariable long accountId,
                                                              @RequestParam long tenantId,
                                                              @RequestParam(defaultValue = "0") long shopId,
                                                              @RequestParam(required = false) Integer status) {
        return Result.success(accountAdjustmentAppService.listByAccount(tenantId, shopId, accountId,
                status, account -> requireScoped(account, tenantId)));
    }

    private void requireScoped(Account account, long tenantId) {
        AccountOwnershipGuard.requireTenantScoped(account, tenantId);
    }

    private FundCommand toFundCommand(long tenantId, long shopId, long accountId, FundCmdReq req,
                                      String idempotencyKey) {
        return new FundCommand(tenantId, shopId, accountId, req.amount(), req.currency(),
                req.businessType(), req.businessNo(), req.businessEventNo(), req.businessRefId(),
                req.remark(), idempotencyKey);
    }
}
