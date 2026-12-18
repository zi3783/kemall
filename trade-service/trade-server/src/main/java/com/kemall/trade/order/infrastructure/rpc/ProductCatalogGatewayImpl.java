package com.kemall.trace.order.infrastructure.rpc;

import com.kemall.product.api.rpc.ProductCatalogRpcService;
import com.kemall.product.api.rpc.ProductSkuSnapshotRpcInfo;
import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;
import com.kemall.trace.order.domain.gateway.ProductCatalogGateway;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 商品目录网关 Dubbo 实现：100 条分片批调用（契约上限 200），异常统一转换。
 */
@Component
public class ProductCatalogGatewayImpl implements ProductCatalogGateway {

    /** Consumer 侧分片大小（项目约定） */
    private static final int SHARD_SIZE = 100;

    @DubboReference(check = false, timeout = 5000, retries = 0)
    private ProductCatalogRpcService productCatalogRpcService;

    @Override
    public Map<Long, ProductSkuSnapshotRpcInfo> batchGetSkuSnapshots(List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> distinct = new LinkedHashSet<>(skuIds);
        List<Long> ids = new ArrayList<>(distinct);
        Map<Long, ProductSkuSnapshotRpcInfo> result = new HashMap<>();
        for (int from = 0; from < ids.size(); from += SHARD_SIZE) {
            List<Long> shard = ids.subList(from, Math.min(from + SHARD_SIZE, ids.size()));
            try {
                List<ProductSkuSnapshotRpcInfo> snapshots = productCatalogRpcService.batchGetSkuSnapshots(shard);
                if (snapshots != null) {
                    snapshots.forEach(s -> result.put(s.getSkuId(), s));
                }
            } catch (Exception e) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_UPSTREAM_RPC_FAILED,
                        Map.of("service", "product-service", "reason", String.valueOf(e.getMessage())));
            }
        }
        return result;
    }
}
