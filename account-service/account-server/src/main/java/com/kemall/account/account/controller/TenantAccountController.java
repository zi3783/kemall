package com.kemall.account.account.controller;

import com.kemall.account.account.application.dto.AdjustmentResp;
import com.kemall.account.account.application.dto.ApplyAdjustmentCommand;
import com.kemall.account.account.application.service.AccountAdjustmentAppService;
import com.kemall.account.account.application.service.AccountManagementAppService;
import com.kemall.account.account.application.service.AccountOpenAppService;
import com.kemall.account.account.application.service.AccountQueryAppService;
import com.kemall.account.account.application.support.AccountOwnershipGuard;
import com.kemall.account.account.controller.dto.AccountOpenReq;
import com.kemall.account.account.controller.dto.AccountPageResp;
import com.kemall.account.account.controller.dto.AccountResp;
import com.kemall.account.account.controller.dto.AdjustmentApplyReq;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOwnerType;
import com.kemall.account.account.domain.model.AccountType;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户账户接口（开户 / 列表 / 详情 / 状态管理）。
 *
 * <p>作用域固定取当前租户（shopId=0），归属主体固定为租户本身
 * （ownerType=TENANT、ownerId=tenantId）。</p>
 */
@Tag(name = "租户账户")
@RestController
@RequestMapping("/v1/account/tenant/accounts")
@RequiredArgsConstructor
public class TenantAccountController {

    private final AccountOpenAppService accountOpenAppService;

    private final AccountQueryAppService accountQueryAppService;

    private final AccountManagementAppService accountManagementAppService;

    private final AccountAdjustmentAppService accountAdjustmentAppService;

    @Operation(summary = "开立租户账户（已存在则幂等返回）")
    @PreAuthorize("hasAuthority('account:tenant:account:open')")
    @PostMapping
    public Result<AccountResp> open(@RequestBody AccountOpenReq req) {
        long tenantId = requireTenant();
        return Result.success(accountOpenAppService.open(tenantId, 0L, AccountOwnerType.TENANT,
                tenantId, AccountType.fromCode(req.accountType()), req.currency()));
    }

    @Operation(summary = "租户维度账户分页")
    @PreAuthorize("hasAuthority('account:tenant:account:query')")
    @GetMapping
    public Result<AccountPageResp> list(@RequestParam(required = false) Integer ownerType,
                                        @RequestParam(required = false) Integer accountType,
                                        @RequestParam(required = false) Integer status,
                                        @RequestParam(required = false) Integer page,
                                        @RequestParam(required = false) Integer size) {
        long tenantId = requireTenant();
        return Result.success(accountQueryAppService.tenantPage(tenantId, ownerType, accountType,
                status, page, size));
    }

    @Operation(summary = "租户账户详情（含余额）")
    @PreAuthorize("hasAuthority('account:tenant:account:query')")
    @GetMapping("/{accountId}")
    public Result<AccountResp> detail(@PathVariable long accountId) {
        return Result.success(accountQueryAppService.tenantDetail(requireTenant(), accountId));
    }

    @Operation(summary = "冻结账户（正常 → 冻结）")
    @PreAuthorize("hasAuthority('account:tenant:account:manage')")
    @PostMapping("/{accountId}/freeze")
    public Result<AccountResp> freeze(@PathVariable long accountId) {
        return Result.success(accountManagementAppService.freeze(requireTenant(), 0L, accountId,
                UserContext.currentUserId()));
    }

    @Operation(summary = "解冻账户（冻结 → 正常）")
    @PreAuthorize("hasAuthority('account:tenant:account:manage')")
    @PostMapping("/{accountId}/unfreeze")
    public Result<AccountResp> unfreeze(@PathVariable long accountId) {
        return Result.success(accountManagementAppService.unfreeze(requireTenant(), 0L, accountId,
                UserContext.currentUserId()));
    }

    @Operation(summary = "关闭账户（终态，要求余额为零）")
    @PreAuthorize("hasAuthority('account:tenant:account:manage')")
    @PostMapping("/{accountId}/close")
    public Result<AccountResp> close(@PathVariable long accountId) {
        return Result.success(accountManagementAppService.close(requireTenant(), 0L, accountId,
                UserContext.currentUserId()));
    }

    @Operation(summary = "调账申请（建单待审批，审批/执行在平台端）")
    @PreAuthorize("hasAuthority('account:tenant:adjustment:apply')")
    @PostMapping("/{accountId}/adjustments")
    public Result<AdjustmentResp> applyAdjustment(@PathVariable long accountId,
                                                  @RequestBody AdjustmentApplyReq req) {
        long tenantId = requireTenant();
        return Result.success(accountAdjustmentAppService.apply(
                new ApplyAdjustmentCommand(tenantId, 0L, accountId, req.adjustmentType(),
                        req.amount(), req.reasonCode(), req.reasonDesc(),
                        UserContext.currentUserId()),
                account -> AccountOwnershipGuard.requireTenantScoped(account, tenantId)));
    }

    @Operation(summary = "调整单列表（时间倒序，最多 100 条）")
    @PreAuthorize("hasAuthority('account:tenant:account:query')")
    @GetMapping("/{accountId}/adjustments")
    public Result<java.util.List<AdjustmentResp>> adjustments(@PathVariable long accountId,
                                                              @RequestParam(required = false) Integer status) {
        long tenantId = requireTenant();
        return Result.success(accountAdjustmentAppService.listByAccount(tenantId, 0L, accountId,
                status, account -> AccountOwnershipGuard.requireTenantScoped(account, tenantId)));
    }

    private long requireTenant() {
        return WorkspaceContexts.currentTenant()
                .orElseThrow(() -> new BusinessException(ErrorCodes.TENANT_REQUIRED));
    }
}
