package com.kemall.inventory.stock.domain.gateway;

/**
 * 店铺-租户归属校验端口（C 端入口专用）。
 *
 * <p>消费者 token 无 tenantId/shopId，C 端 RPC 的租户上下文由调用方显式传入，
 * 本端口负责防御性校验：店铺存在、属于传入租户、店铺启用、租户未冻结。</p>
 */
public interface ShopTenancyGateway {

    /**
     * 校验店铺可操作。
     *
     * @throws com.kemall.inventory.stock.domain.exception.StockBusinessException
     *         店铺不存在 / 归属不匹配 / 店铺停用 / 租户冻结 / RPC 不可用（fail-close）
     */
    void assertShopOperable(long tenantId, long shopId);
}
