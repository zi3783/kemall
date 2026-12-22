package com.kemall.account.outbox.controller;

import com.kemall.account.outbox.application.service.OutboxAdminAppService;
import com.kemall.account.outbox.controller.dto.OutboxFailedPageResp;
import com.kemall.account.outbox.controller.dto.OutboxMessageResp;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 Outbox 排查接口（失败消息分页 / 人工重投）。
 *
 * <p>仅平台侧可用：失败消息跨租户，重投为高危操作，需单独权限点。</p>
 */
@Tag(name = "平台 Outbox 排查")
@RestController
@RequestMapping("/v1/account/platform/outbox")
@RequiredArgsConstructor
public class PlatformOutboxController {

    private final OutboxAdminAppService outboxAdminAppService;

    @Operation(summary = "投递失败消息分页")
    @PreAuthorize("hasAuthority('account:platform:outbox:query')")
    @GetMapping("/failed")
    public Result<OutboxFailedPageResp> failed(@RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer size) {
        return Result.success(outboxAdminAppService.pageFailed(page, size));
    }

    @Operation(summary = "人工重投（失败 → 待投递并立即投递）")
    @PreAuthorize("hasAuthority('account:platform:outbox:retry')")
    @PostMapping("/{id}/retry")
    public Result<OutboxMessageResp> retry(@PathVariable long id) {
        return Result.success(outboxAdminAppService.retry(id, UserContext.currentUserId()));
    }
}
