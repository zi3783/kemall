package com.kemall.seckill.error;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import reactor.core.publisher.Mono;

/**
 * WebFlux 全局异常出口（函数式路由没有 {@code @ControllerAdvice} 的等价位，统一用它渲染 {@link Result}）。
 *
 * <p>顺序 {@code -2}：先于 Boot 默认的 {@code DefaultErrorWebExceptionHandler}（-1）处理。</p>
 */
@Slf4j
@Order(-2)
@Component
@RequiredArgsConstructor
public class SeckillErrorWebExceptionHandler implements ErrorWebExceptionHandler {

    private final ObjectMapper objectMapper;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        ServerHttpResponse response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.error(ex);
        }
        Result<Void> body;
        HttpStatus status;
        if (ex instanceof BusinessException businessException) {
            body = Result.fail(businessException.getCode(), businessException.getMessage());
            status = HttpStatus.valueOf(businessException.httpStatus());
            if (log.isDebugEnabled()) {
                log.debug("[SECKILL] 业务异常 path={} code={} msg={}",
                        exchange.getRequest().getPath(), businessException.getCode(), businessException.getMessage());
            }
        } else if (ex instanceof ServerWebInputException || ex instanceof JsonProcessingException) {
            body = Result.fail(ErrorCodes.PARAM_INVALID);
            status = HttpStatus.BAD_REQUEST;
        } else if (ex instanceof ResponseStatusException responseStatusException) {
            body = Result.fail(responseStatusException.getStatusCode().value(), responseStatusException.getReason());
            status = HttpStatus.valueOf(responseStatusException.getStatusCode().value());
        } else {
            log.error("[SECKILL] 未预期异常 path={}", exchange.getRequest().getPath(), ex);
            body = Result.fail(ErrorCodes.SYSTEM_ERROR);
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException e) {
            return Mono.error(ex);
        }
        return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
    }
}
