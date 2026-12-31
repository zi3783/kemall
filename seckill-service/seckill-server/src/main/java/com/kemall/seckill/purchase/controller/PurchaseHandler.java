package com.kemall.seckill.purchase.controller;

import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.error.SeckillErrorCode;
import com.kemall.seckill.infrastructure.web.RouteSupport;
import com.kemall.seckill.purchase.application.PurchaseAppService;
import com.kemall.seckill.purchase.controller.dto.PurchaseRequest;
import com.kemall.seckill.security.SeckillPrincipalContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

/**
 * 抢购接口（C 端，仅要求登录态）。
 *
 * <p>幂等：{@code Idempotency-Key} 即 {@code requestNo}，同号重放返回首次结果；
 * 首次请求处理中时返回 409，调用方应改为轮询查询接口。</p>
 */
@Component
@RequiredArgsConstructor
public class PurchaseHandler {

    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final PurchaseAppService purchaseAppService;

    public Mono<ServerResponse> purchase(ServerRequest request) {
        String requestNo = request.headers().firstHeader(IDEMPOTENCY_HEADER);
        return SeckillPrincipalContext.required()
                .flatMap(principal -> RouteSupport.requiredBody(request, PurchaseRequest.class)
                        .flatMap(body -> {
                            if (body.seckillSkuId() == null || body.seckillSkuId() <= 0) {
                                throw SeckillBusinessException.of(ErrorCodes.PARAM_INVALID,
                                        "seckillSkuId", body.seckillSkuId());
                            }
                            int quantity = body.quantity() == null ? 1 : body.quantity();
                            return purchaseAppService.purchase(principal, requestNo, body.seckillSkuId(), quantity);
                        }))
                .flatMap(RouteSupport::ok);
    }

    public Mono<ServerResponse> query(ServerRequest request) {
        String requestNo = request.pathVariable("requestNo");
        if (requestNo == null || requestNo.isBlank()) {
            return Mono.error(SeckillBusinessException.of(SeckillErrorCode.REQUEST_PARAM_INVALID,
                    "requestNo", requestNo));
        }
        return SeckillPrincipalContext.required()
                .flatMap(principal -> purchaseAppService.query(requestNo))
                .flatMap(RouteSupport::ok);
    }
}
