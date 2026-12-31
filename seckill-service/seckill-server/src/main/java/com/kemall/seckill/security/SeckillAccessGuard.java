package com.kemall.seckill.security;

import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.seckill.error.SeckillBusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * 管理端权限校验（按工作空间拼四段式权限码，一次请求只读一次权限缓存）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillAccessGuard {

    private static final String PREFIX = "seckill:";

    private final SeckillAuthorityLoader authorityLoader;

    /**
     * 校验当前主体是否具备 {@code seckill:{workspace}:{resource}:{action}}。
     *
     * @return 校验通过时返回原主体，便于链式继续
     */
    public Mono<SeckillPrincipal> require(SeckillPrincipal principal, String resource, String action) {
        String code = permissionCode(principal, resource, action);
        if (code == null) {
            return Mono.error(new SeckillBusinessException(ErrorCodes.FORBIDDEN));
        }
        return authorityLoader.load(principal)
                .flatMap(authorities -> {
                    if (authorities.contains(code)) {
                        return Mono.just(principal);
                    }
                    log.warn("[SECKILL][SEC] 权限不足 userId={} require={}", principal.userId(), code);
                    return Mono.error(new SeckillBusinessException(ErrorCodes.FORBIDDEN));
                });
    }

    /**
     * 拼权限码：店铺空间用 shop 段，租户空间用 tenant 段；无工作空间返回 null。
     */
    private String permissionCode(SeckillPrincipal principal, String resource, String action) {
        if (principal.inShopWorkspace()) {
            return PREFIX + "shop:" + resource + ":" + action;
        }
        if (principal.tenantId() != null) {
            return PREFIX + "tenant:" + resource + ":" + action;
        }
        return null;
    }

    /**
     * 管理端租户上下文：缺失即 400。
     */
    public static long tenantId(SeckillPrincipal principal) {
        if (principal.tenantId() == null) {
            throw new SeckillBusinessException(ErrorCodes.TENANT_REQUIRED);
        }
        return principal.tenantId();
    }

    /**
     * 店铺上下文：租户级运营为 0。
     */
    public static long shopId(SeckillPrincipal principal) {
        return principal.shopId() == null ? 0L : principal.shopId();
    }
}
