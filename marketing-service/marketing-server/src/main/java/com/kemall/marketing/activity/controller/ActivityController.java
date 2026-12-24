package com.kemall.marketing.activity.controller;

import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.marketing.activity.application.command.CreateActivityCommand;
import com.kemall.marketing.activity.application.command.SaveRuleCommand;
import com.kemall.marketing.activity.application.command.SaveScopeCommand;
import com.kemall.marketing.activity.application.command.UpdateActivityCommand;
import com.kemall.marketing.activity.application.dto.ActivityDetailResp;
import com.kemall.marketing.activity.application.dto.ActivityResp;
import com.kemall.marketing.activity.application.dto.RulePreviewResp;
import com.kemall.marketing.activity.application.service.ActivityAppService;
import com.kemall.marketing.activity.domain.model.ActivityStatus;
import com.kemall.marketing.activity.domain.model.ActivityType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 营销活动接口（同时支持租户级与店铺级，作用域由登录上下文自动判定）。
 *
 * <p>版本管理策略：保存规则时自动判定——未发布则覆盖当前 DRAFT 版本，已发布则新建 DRAFT 版本；
 * 已发布版本的 rule/scope 不可变，订单结算按创建时锁定的 rule_version 取数。</p>
 */
@Tag(name = "营销活动")
@RestController
@RequestMapping("/v1/marketing/shop/activities")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityAppService activityAppService;

    @Operation(summary = "创建活动（DRAFT）")
    @PostMapping
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:create', 'marketing:shop:activity:create')")
    public Result<ActivityResp> create(@Valid @RequestBody CreateActivityCommand cmd) {
        return Result.success(activityAppService.createActivity(cmd));
    }

    @Operation(summary = "编辑活动基础信息（仅 DRAFT）")
    @PutMapping("/{activityNo}")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:update', 'marketing:shop:activity:update')")
    public Result<ActivityResp> update(@PathVariable String activityNo,
                                       @Valid @RequestBody UpdateActivityCommand cmd) {
        return Result.success(activityAppService.updateActivity(activityNo, cmd));
    }

    @Operation(summary = "保存规则（自动处理版本：未发布覆盖、已发布新建；可选 copyFromVersion 复制旧版本）")
    @PostMapping("/{activityNo}/rules")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:update', 'marketing:shop:activity:update')")
    public Result<Void> saveRule(@PathVariable String activityNo,
                                 @Valid @RequestBody SaveRuleCommand cmd) {
        activityAppService.saveRule(activityNo, cmd);
        return Result.success();
    }

    @Operation(summary = "保存规则适用范围（基于当前 DRAFT 版本，ruleId 须属于该版本）")
    @PostMapping("/{activityNo}/rules/{ruleId}/scopes")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:update', 'marketing:shop:activity:update')")
    public Result<Void> saveScope(@PathVariable String activityNo,
                                  @PathVariable long ruleId,
                                  @Valid @RequestBody SaveScopeCommand cmd) {
        activityAppService.saveScope(activityNo, ruleId, cmd);
        return Result.success();
    }

    @Operation(summary = "规则预览校验（当前 DRAFT 版本）")
    @GetMapping("/{activityNo}/preview")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:query', 'marketing:shop:activity:query')")
    public Result<RulePreviewResp> preview(@PathVariable String activityNo) {
        return Result.success(activityAppService.previewRule(activityNo));
    }

    @Operation(summary = "发布活动（发布当前 DRAFT 版本）")
    @PostMapping("/{activityNo}/publish")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:publish', 'marketing:shop:activity:publish')")
    public Result<ActivityResp> publish(@PathVariable String activityNo) {
        return Result.success(activityAppService.publish(activityNo));
    }

    @Operation(summary = "暂停活动")
    @PostMapping("/{activityNo}/pause")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:publish', 'marketing:shop:activity:publish')")
    public Result<ActivityResp> pause(@PathVariable String activityNo) {
        return Result.success(activityAppService.pause(activityNo));
    }

    @Operation(summary = "恢复活动")
    @PostMapping("/{activityNo}/resume")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:publish', 'marketing:shop:activity:publish')")
    public Result<ActivityResp> resume(@PathVariable String activityNo) {
        return Result.success(activityAppService.resume(activityNo));
    }

    @Operation(summary = "结束活动")
    @PostMapping("/{activityNo}/end")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:publish', 'marketing:shop:activity:publish')")
    public Result<ActivityResp> end(@PathVariable String activityNo) {
        return Result.success(activityAppService.end(activityNo));
    }

    @Operation(summary = "取消活动")
    @PostMapping("/{activityNo}/cancel")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:publish', 'marketing:shop:activity:publish')")
    public Result<ActivityResp> cancel(@PathVariable String activityNo) {
        return Result.success(activityAppService.cancel(activityNo));
    }

    @Operation(summary = "活动分页列表")
    @GetMapping
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:query', 'marketing:shop:activity:query')")
    public Result<PageResult<ActivityResp>> page(@RequestParam(required = false) Integer activityType,
                                                 @RequestParam(required = false) Integer status,
                                                 @RequestParam(required = false) String activityName,
                                                 @RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        ActivityType type = activityType == null ? null : ActivityType.fromCode(activityType);
        ActivityStatus st = status == null ? null : ActivityStatus.fromCode(status);
        return Result.success(activityAppService.page(type, st, activityName, page, size));
    }

    @Operation(summary = "活动详情（含当前发布版本规则与范围）")
    @GetMapping("/{activityNo}")
    @PreAuthorize("hasAnyAuthority('marketing:tenant:activity:query', 'marketing:shop:activity:query')")
    public Result<ActivityDetailResp> detail(@PathVariable String activityNo) {
        return Result.success(activityAppService.detail(activityNo));
    }
}
