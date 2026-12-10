package com.kemall.inventory.stock.infrastructure.gateway;

import com.kemall.iam.api.rpc.IamTenancyRpcService;
import com.kemall.iam.api.rpc.dto.ShopTenancyRpcInfo;
import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;
import com.kemall.inventory.stock.domain.gateway.ShopTenancyGateway;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.stereotype.Component;

/**
 * 店铺-租户归属校验端口的 Dubbo RPC 适配器（调 iam-service）。
 *
 * <p>fail-close：RPC 异常、店铺不存在、归属不匹配、状态不可用均拒绝，
 * 不静默放行。归属数据极少变更，后续可加 Redis 短 TTL 缓存。</p>
 */
@Slf4j
@Component
public class ShopTenancyGatewayRpcAdapter implements ShopTenancyGateway {

    /** 店铺 / 租户正常状态码（与 iam ShopStatus.ACTIVE / TenantStatus.ACTIVE 一致） */
    private static final int STATUS_ACTIVE = 1;

    @DubboReference(check = false, retries = 0, timeout = 3000)
    private IamTenancyRpcService iamTenancyRpcService;

    @Override
    public void assertShopOperable(long tenantId, long shopId) {
        ShopTenancyRpcInfo info;
        try {
            info = iamTenancyRpcService.getShopTenancy(shopId);
        } catch (RpcException e) {
            log.warn("[INVENTORY][RPC] 店铺归属查询失败 shopId={}，拒绝操作: {}", shopId, e.getMessage());
            throw new StockBusinessException(StockErrorCode.STOCK_SHOP_UNAVAILABLE);
        }
        if (info == null
                || info.getTenantId() == null || info.getTenantId() != tenantId
                || info.getShopStatus() == null || info.getShopStatus() != STATUS_ACTIVE
                || info.getTenantStatus() == null || info.getTenantStatus() != STATUS_ACTIVE) {
            log.warn("[INVENTORY][RPC] 店铺归属/状态校验失败 tenantId={} shopId={} info={}", tenantId, shopId, info);
            throw new StockBusinessException(StockErrorCode.STOCK_SHOP_UNAVAILABLE);
        }
    }
}
