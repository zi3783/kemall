package com.kemall.seckill.activity.controller;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

/**
 * 秒杀活动路由（函数式，无注解 Controller）。
 */
@Configuration(proxyBeanMethods = false)
public class ActivityRouterConfig {

    @Bean
    public RouterFunction<ServerResponse> activityRoutes(ActivityHandler handler) {
        return RouterFunctions.route()
                .path("/v1/seckill/activities", builder -> builder
                        .POST("", handler::create)
                        .GET("", handler::list)
                        .GET("/{activityId}", handler::detail)
                        .PUT("/{activityId}", handler::update)
                        .POST("/{activityId}/publish", handler::publish)
                        .POST("/{activityId}/cancel", handler::cancel))
                .build();
    }
}
