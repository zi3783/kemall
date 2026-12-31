package com.kemall.seckill.activity.controller;

import com.kemall.common.contract.result.PageQuery;
import com.kemall.seckill.activity.application.ActivityAppService;
import com.kemall.seckill.activity.application.dto.ActivityUpsertCommand;
import com.kemall.seckill.activity.controller.dto.ActivityUpsertRequest;
import com.kemall.seckill.infrastructure.web.RouteSupport;
import com.kemall.seckill.preheat.application.PreheatAppService;
import com.kemall.seckill.security.SeckillAccessGuard;
import com.kemall.seckill.security.SeckillPermissionCodes;
import com.kemall.seckill.security.SeckillPrincipal;
import com.kemall.seckill.security.SeckillPrincipalContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * 秒杀活动管理接口（函数式 Handler）。
 *
 * <p>所有接口都需要登录态 + 管理端权限码，权限段按工作空间在 {@link SeckillAccessGuard} 内解析。</p>
 */
@Component
@RequiredArgsConstructor
public class ActivityHandler {

    private final ActivityAppService activityAppService;

    private final PreheatAppService preheatAppService;

    private final SeckillAccessGuard accessGuard;

    public Mono<ServerResponse> create(ServerRequest request) {
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_ACTIVITY, SeckillPermissionCodes.ACTION_CREATE)
                        .flatMap(scoped -> RouteSupport.requiredBody(request, ActivityUpsertRequest.class)
                                .flatMap(body -> activityAppService.create(
                                        SeckillAccessGuard.tenantId(scoped),
                                        SeckillAccessGuard.shopId(scoped), toCommand(body)))))
                .flatMap(RouteSupport::ok);
    }

    public Mono<ServerResponse> list(ServerRequest request) {
        PageQuery pageQuery = PageQuery.of(RouteSupport.queryLong(request, "page", PageQuery.DEFAULT_PAGE),
                RouteSupport.queryLong(request, "size", PageQuery.DEFAULT_SIZE));
        Integer status = RouteSupport.queryInteger(request, "status");
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_ACTIVITY, SeckillPermissionCodes.ACTION_LIST)
                        .flatMap(scoped -> activityAppService.list(SeckillAccessGuard.tenantId(scoped),
                                SeckillAccessGuard.shopId(scoped), status, pageQuery)))
                .flatMap(RouteSupport::ok);
    }

    public Mono<ServerResponse> detail(ServerRequest request) {
        long activityId = RouteSupport.pathLong(request, "activityId");
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_ACTIVITY, SeckillPermissionCodes.ACTION_DETAIL)
                        .flatMap(scoped -> activityAppService.detail(activityId,
                                SeckillAccessGuard.tenantId(scoped), SeckillAccessGuard.shopId(scoped))))
                .flatMap(RouteSupport::ok);
    }

    public Mono<ServerResponse> update(ServerRequest request) {
        long activityId = RouteSupport.pathLong(request, "activityId");
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_ACTIVITY, SeckillPermissionCodes.ACTION_UPDATE)
                        .flatMap(scoped -> RouteSupport.requiredBody(request, ActivityUpsertRequest.class)
                                .flatMap(body -> activityAppService.update(activityId,
                                        SeckillAccessGuard.tenantId(scoped),
                                        SeckillAccessGuard.shopId(scoped), toCommand(body)))))
                .flatMap(RouteSupport::ok);
    }

    /**
     * 发布：按配额切分库存桶并写入 Redis（幂等，可重复执行）。
     */
    public Mono<ServerResponse> publish(ServerRequest request) {
        long activityId = RouteSupport.pathLong(request, "activityId");
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_ACTIVITY, SeckillPermissionCodes.ACTION_PUBLISH)
                        .flatMap(scoped -> preheatAppService.publish(activityId,
                                SeckillAccessGuard.tenantId(scoped), SeckillAccessGuard.shopId(scoped))))
                .flatMap(RouteSupport::ok);
    }

    /**
     * 取消：停止继续售卖并清理秒杀商品快照（扣减凭证保留到 TTL 结束，供核账）。
     */
    public Mono<ServerResponse> cancel(ServerRequest request) {
        long activityId = RouteSupport.pathLong(request, "activityId");
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_ACTIVITY, SeckillPermissionCodes.ACTION_CANCEL)
                        .flatMap(scoped -> preheatAppService.cancel(activityId,
                                SeckillAccessGuard.tenantId(scoped), SeckillAccessGuard.shopId(scoped))))
                .flatMap(RouteSupport::ok);
    }

    private static ActivityUpsertCommand toCommand(ActivityUpsertRequest body) {
        return new ActivityUpsertCommand(body.activityName(), body.currency(), body.startAt(),
                body.endAt(), body.preheatAt(), body.description());
    }
}
