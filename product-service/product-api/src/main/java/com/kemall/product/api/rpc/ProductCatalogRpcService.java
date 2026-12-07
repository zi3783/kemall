package com.kemall.product.api.rpc;

import java.util.List;

/**
 * 商品目录 RPC 契约（Dubbo）。
 *
 * <p>本期只定义契约，不注册 Provider/Consumer；后续由 product-server 实现、
 * cart-server 通过 Dubbo 引用并适配为购物车域的商品快照。</p>
 */
public interface ProductCatalogRpcService {

    /**
     * 按 SKU ID 批量查询商品快照。
     *
     * <p>已删除或不存在的 SKU 不出现在返回结果中；调用方据此判定失效。</p>
     *
     * @param skuIds SKU ID 集合
     * @throws IllegalArgumentException skuIds 数量超过 200
     */
    List<ProductSkuSnapshotRpcInfo> batchGetSkuSnapshots(List<Long> skuIds);
}
