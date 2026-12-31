package com.kemall.seckill.skuquota.controller;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

/**
 * 秒杀商品配额路由：活动维度（列表/新增）与配额维度（修改/启停）。
 */
@Configuration(proxyBeanMethods = false)
public class SkuQuotaRouterConfig {

    @Bean
    public RouterFunction<ServerResponse> skuQuotaRoutes(SkuQuotaHandler handler) {
        return RouterFunctions.route()
                .path("/v1/seckill/activities/{activityId}/skus", builder -> builder
                        .GET("", handler::list)
                        .POST("", handler::create))
                .path("/v1/seckill/skus", builder -> builder
                        .PUT("/{skuQuotaId}", handler::update)
                        .PUT("/{skuQuotaId}/status", handler::changeStatus))
                .build();
    }
}
