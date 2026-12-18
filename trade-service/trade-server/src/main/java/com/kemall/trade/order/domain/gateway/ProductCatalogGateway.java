package com.kemall.trade.order.domain.gateway;

import com.kemall.product.api.rpc.ProductSkuSnapshotRpcInfo;

import java.util.List;
import java.util.Map;

/**
 * 商品目录网关（domain 端口，infra 层 Dubbo 实现）。
 */
public interface ProductCatalogGateway {

    /**
     * 批量获取 SKU 下单快照（价格/名称/规格/主图），供订单创建保存。
     *
     * <p>单次请求上限 200，实现侧按 100 条分片批调用。</p>
     */
    Map<Long, ProductSkuSnapshotRpcInfo> batchGetSkuSnapshots(List<Long> skuIds);
}
