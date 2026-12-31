package com.kemall.seckill.infrastructure.web;

import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.seckill.error.SeckillBusinessException;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * 函数式路由的通用 Web 工具（技术适配层：统一响应包装、路径变量与请求体解析）。
 */
public final class RouteSupport {

    private RouteSupport() {
    }

    public static <T> Mono<ServerResponse> ok(T data) {
        return ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(Result.success(data));
    }

    public static long pathLong(ServerRequest request, String name) {
        String raw = request.pathVariable(name);
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, name, raw);
        }
    }

    public static <T> Mono<T> requiredBody(ServerRequest request, Class<T> type) {
        return request.bodyToMono(type)
                .switchIfEmpty(Mono.error(SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, "body", "required")));
    }

    public static long queryLong(ServerRequest request, String name, long defaultValue) {
        return request.queryParam(name).map(raw -> {
            try {
                return Long.parseLong(raw);
            } catch (NumberFormatException e) {
                throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, name, raw);
            }
        }).orElse(defaultValue);
    }

    public static Integer queryInteger(ServerRequest request, String name) {
        return request.queryParam(name).map(raw -> {
            try {
                return Integer.valueOf(raw);
            } catch (NumberFormatException e) {
                throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID, name, raw);
            }
        }).orElse(null);
    }
}
