package com.kemall.account.account.controller;

import com.kemall.account.account.application.service.AccountFlowQueryAppService;
import com.kemall.account.account.application.service.AccountManagementAppService;
import com.kemall.account.account.application.service.AccountOpenAppService;
import com.kemall.account.account.application.service.AccountQueryAppService;
import com.kemall.account.account.controller.dto.AccountLedgerPageResp;
import com.kemall.account.account.controller.dto.AccountOpenReq;
import com.kemall.account.account.controller.dto.AccountPageResp;
import com.kemall.account.account.controller.dto.AccountResp;
import com.kemall.account.account.controller.dto.AccountTransactionPageResp;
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
}
