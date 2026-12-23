package com.kemall.iam.customer.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.iam.api.dto.customer.CustomerSpaceContextInfo;
import com.kemall.iam.api.dto.customer.CustomerSpaceSwitchRequest;
import com.kemall.iam.auth.application.support.SecurityPrincipalHolder;
import com.kemall.iam.customer.application.service.CustomerSpaceAppService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消费者空间接口（仅消费者级别，与管理员工作空间协议无关）。
 * <p>
 * 切换后的上下文仅存 Redis（关联当前会话，会话过期/撤销后不可用），
 * 不重签 Token、不修改 JWT claims。仅需登录，无权限码。
 */
@RestController
@RequestMapping("/v1/customer/space")
@RequiredArgsConstructor
@Tag(name = "消费者空间")
public class CustomerSpaceController {

    private final CustomerSpaceAppService customerSpaceAppService;

    @Operation(summary = "切换消费者租户/店铺空间")
    @PostMapping("/switch")
    public Result<CustomerSpaceContextInfo> switchSpace(@Valid @RequestBody CustomerSpaceSwitchRequest request) {
        return Result.success(customerSpaceAppService.switchSpace(
                SecurityPrincipalHolder.currentUserId(),
                SecurityPrincipalHolder.currentSessionId(),
                request));
    }

    @Operation(summary = "当前消费者空间（无上下文或会话失效时返回 NONE）")
    @GetMapping("/current")
    public Result<CustomerSpaceContextInfo> current() {
        return Result.success(customerSpaceAppService.getCurrent(
                SecurityPrincipalHolder.currentUserId(),
                SecurityPrincipalHolder.currentSessionId()));
    }

    @Operation(summary = "离开当前消费者空间（幂等）")
    @PostMapping("/leave")
    public Result<Void> leave() {
        customerSpaceAppService.leave(SecurityPrincipalHolder.currentSessionId());
        return Result.success();
    }
}
