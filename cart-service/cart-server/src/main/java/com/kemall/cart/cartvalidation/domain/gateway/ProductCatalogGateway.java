package com.kemall.cart.cartvalidation.domain.gateway;

import com.kemall.cart.cartvalidation.domain.model.ProductSkuSnapshot;

import java.util.Collection;
import java.util.Map;

/**
 * 商品目录查询端口（防腐层）。
 *
 * <p>本期只定义端口；Dubbo 接入后由基础设施层用
 * {@code @DubboReference ProductCatalogRpcService} 实现。</p>
 */
public interface ProductCatalogGateway {

    /**
     * 按 SKU ID 批量查询商品快照，返回 skuId → 快照。
     * 不存在/已删除的 SKU 不出现在结果中。
     */
    Map<Long, ProductSkuSnapshot> getSnapshots(Collection<Long> skuIds);
}
