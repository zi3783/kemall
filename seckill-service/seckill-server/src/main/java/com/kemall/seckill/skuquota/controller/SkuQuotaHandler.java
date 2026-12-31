package com.kemall.seckill.skuquota.controller;

import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.seckill.infrastructure.web.RouteSupport;
import com.kemall.seckill.skuquota.application.SkuQuotaAppService;
import com.kemall.seckill.skuquota.application.dto.SkuQuotaUpsertCommand;
import com.kemall.seckill.skuquota.controller.dto.SkuQuotaStatusRequest;
import com.kemall.seckill.skuquota.controller.dto.SkuQuotaUpsertRequest;
import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.security.SeckillAccessGuard;
import com.kemall.seckill.security.SeckillPermissionCodes;
import com.kemall.seckill.security.SeckillPrincipalContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * 秒杀商品配额管理接口（函数式 Handler）。
 */
@Component
@RequiredArgsConstructor
public class SkuQuotaHandler {

    private final SkuQuotaAppService skuQuotaAppService;

    private final SeckillAccessGuard accessGuard;

    public Mono<ServerResponse> list(ServerRequest request) {
        long activityId = RouteSupport.pathLong(request, "activityId");
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_SKU, SeckillPermissionCodes.ACTION_LIST)
                        .flatMap(scoped -> skuQuotaAppService.listByActivity(activityId,
                                SeckillAccessGuard.tenantId(scoped), SeckillAccessGuard.shopId(scoped))))
                .flatMap(RouteSupport::ok);
    }

    public Mono<ServerResponse> create(ServerRequest request) {
        long activityId = RouteSupport.pathLong(request, "activityId");
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_SKU, SeckillPermissionCodes.ACTION_CREATE)
                        .flatMap(scoped -> RouteSupport.requiredBody(request, SkuQuotaUpsertRequest.class)
                                .flatMap(body -> skuQuotaAppService.create(
                                        SeckillAccessGuard.tenantId(scoped),
                                        SeckillAccessGuard.shopId(scoped), activityId, toCommand(body)))))
                .flatMap(RouteSupport::ok);
    }

    public Mono<ServerResponse> update(ServerRequest request) {
        long skuQuotaId = RouteSupport.pathLong(request, "skuQuotaId");
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_SKU, SeckillPermissionCodes.ACTION_UPDATE)
                        .flatMap(scoped -> RouteSupport.requiredBody(request, SkuQuotaUpsertRequest.class)
                                .flatMap(body -> skuQuotaAppService.update(skuQuotaId,
                                        SeckillAccessGuard.tenantId(scoped), toCommand(body)))))
                .flatMap(RouteSupport::ok);
    }

    public Mono<ServerResponse> changeStatus(ServerRequest request) {
        long skuQuotaId = RouteSupport.pathLong(request, "skuQuotaId");
        return SeckillPrincipalContext.required()
                .flatMap(principal -> accessGuard
                        .require(principal, SeckillPermissionCodes.RESOURCE_SKU, SeckillPermissionCodes.ACTION_UPDATE)
                        .flatMap(scoped -> RouteSupport.requiredBody(request, SkuQuotaStatusRequest.class)
                                .flatMap(body -> {
                                    if (body.status() == null) {
                                        throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, "status", null);
                                    }
                                    return skuQuotaAppService.changeStatus(skuQuotaId,
                                            SeckillAccessGuard.tenantId(scoped),
                                            SeckillAccessGuard.shopId(scoped), body.status());
                                })))
                .flatMap(RouteSupport::ok);
    }

    private static SkuQuotaUpsertCommand toCommand(SkuQuotaUpsertRequest body) {
        return new SkuQuotaUpsertCommand(body.spuId(), body.skuId(), body.skuName(), body.currency(),
                body.originPrice(), body.seckillPrice(), body.quotaTotal(), body.limitPerUser(), body.sortNo());
    }
}
