package com.kemall.inventory.stock.infrastructure.gateway;

import com.kemall.inventory.stock.domain.gateway.ProductCatalogGateway;
import com.kemall.inventory.stock.domain.model.SkuOwnershipView;
import com.kemall.product.api.rpc.ProductCatalogRpcService;
import com.kemall.product.api.rpc.ProductSkuSnapshotRpcInfo;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 商品目录查询端口的 Dubbo RPC 适配器。
 *
 * <p>RPC 异常（网络抖动 / Provider 超时）降级返回空 Map——
 * 调用方会把结果中缺失的 SKU 判定为无权操作（fail-close），不静默放行。</p>
 */
@Slf4j
@Component
public class ProductCatalogGatewayRpcAdapter implements ProductCatalogGateway {

    @DubboReference(check = false, retries = 0, timeout = 3000)
    private ProductCatalogRpcService productCatalogRpcService;

    @Override
    public Map<Long, SkuOwnershipView> getOwnershipViews(Collection<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> ids = List.copyOf(skuIds);
        try {
            List<ProductSkuSnapshotRpcInfo> rpcResult = productCatalogRpcService.batchGetSkuSnapshots(ids);
            if (rpcResult == null || rpcResult.isEmpty()) {
                return Collections.emptyMap();
            }
            Map<Long, SkuOwnershipView> result = new HashMap<>(rpcResult.size() * 2);
            for (ProductSkuSnapshotRpcInfo info : rpcResult) {
                if (info != null && info.getSkuId() != null) {
                    result.put(info.getSkuId(), new SkuOwnershipView(
                            info.getSkuId(), info.getTenantId(), info.getShopId(), info.getSkuStatus()));
                }
            }
            return result;
        } catch (RpcException e) {
            log.warn("[INVENTORY][RPC] 商品目录查询失败，skuIds={}，降级为空结果: {}", ids, e.getMessage());
            return Collections.emptyMap();
        }
    }
}
