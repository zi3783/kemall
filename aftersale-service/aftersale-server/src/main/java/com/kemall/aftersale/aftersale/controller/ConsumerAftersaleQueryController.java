package com.kemall.aftersale.aftersale.controller;

import com.kemall.aftersale.aftersale.application.service.AftersaleQueryAppService;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleDetailResp;
import com.kemall.aftersale.aftersale.controller.dto.AftersalePageResp;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.context.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 消费者售后查询接口（我的售后单 / 详情 / 进度日志）。
 *
 * <p>消费者访问令牌不携带租户/店铺上下文：{@code tenantId} 由调用方传入并校验
 * （服务端以（tenantId, aftersaleNo）定位，跨租户查不到即拒绝）；身份（userId）
 * 取自访问令牌，列表按用户过滤、详情与日志强校验归属，防越权枚举。</p>
 */
@Tag(name = "消费者售后查询")
@RestController
@RequestMapping("/v1/aftersale/orders")
@RequiredArgsConstructor
public class ConsumerAftersaleQueryController {

    private final AftersaleQueryAppService aftersaleQueryAppService;

    @Operation(summary = "我的售后单分页（可按状态/类型筛选）")
    @GetMapping
    public Result<AftersalePageResp> myOrders(
            @Parameter(description = "租户 ID（由调用方传入）")
            @RequestParam long tenantId,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        long userId = UserContext.required().getUserId();
        return Result.success(aftersaleQueryAppService.myOrders(tenantId, userId,
                status, type, page, size));
    }

    @Operation(summary = "售后单详情（含退货包裹 / 验收记录 / 退款进度）")
    @GetMapping("/{aftersaleNo}")
    public Result<AftersaleDetailResp> detail(
            @PathVariable String aftersaleNo,
            @Parameter(description = "租户 ID（由调用方传入）")
            @RequestParam long tenantId) {
        long userId = UserContext.required().getUserId();
        return Result.success(aftersaleQueryAppService.detail(tenantId, aftersaleNo, userId));
    }

    @Operation(summary = "售后进度日志（时间升序）")
    @GetMapping("/{aftersaleNo}/logs")
    public Result<List<AftersalePageResp.LogItem>> logs(
            @PathVariable String aftersaleNo,
            @Parameter(description = "租户 ID（由调用方传入）")
            @RequestParam long tenantId) {
        long userId = UserContext.required().getUserId();
        return Result.success(aftersaleQueryAppService.logs(tenantId, aftersaleNo, userId));
    }
}
