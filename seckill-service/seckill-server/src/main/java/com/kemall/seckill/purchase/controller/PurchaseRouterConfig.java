package com.kemall.seckill.purchase.controller;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

/**
 * 抢购路由。
 */
@Configuration(proxyBeanMethods = false)
public class PurchaseRouterConfig {

    @Bean
    public RouterFunction<ServerResponse> purchaseRoutes(PurchaseHandler handler) {
        return RouterFunctions.route()
                .path("/v1/seckill/requests", builder -> builder
                        .POST("", handler::purchase)
                        .GET("/{requestNo}", handler::query))
                .build();
    }
}
