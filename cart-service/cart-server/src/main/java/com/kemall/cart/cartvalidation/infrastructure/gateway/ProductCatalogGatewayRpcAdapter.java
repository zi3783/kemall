package com.kemall.cart.cartvalidation.infrastructure.gateway;

import com.kemall.cart.cartvalidation.domain.gateway.ProductCatalogGateway;
import com.kemall.cart.cartvalidation.domain.model.ProductSkuSnapshot;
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
 * <p>Domain 层只依赖 {@link ProductCatalogGateway} 接口，
 * 本适配器用 {@code @DubboReference} 调用 product-server 的 Provider，
 * 将 RPC DTO 转换为域内 {@link ProductSkuSnapshot} record。</p>
 *
 * <p>RPC 异常（网络抖动 / Provider 超时）降级返回空 Map——
 * Domain 层会把空结果中的 SKU 判定为不存在/不可售，不会静默放行。</p>
 */
@Slf4j
@Component
public class ProductCatalogGatewayRpcAdapter implements ProductCatalogGateway {

    @DubboReference(check = false, retries = 0, timeout = 3000)
    private ProductCatalogRpcService productCatalogRpcService;

    @Override
    public Map<Long, ProductSkuSnapshot> getSnapshots(Collection<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> ids = List.copyOf(skuIds);
        try {
            List<ProductSkuSnapshotRpcInfo> rpcResult =
                    productCatalogRpcService.batchGetSkuSnapshots(ids);
            if (rpcResult == null || rpcResult.isEmpty()) {
                return Collections.emptyMap();
            }
            Map<Long, ProductSkuSnapshot> result = new HashMap<>(rpcResult.size() * 2);
            for (ProductSkuSnapshotRpcInfo info : rpcResult) {
                if (info != null && info.getSkuId() != null) {
                    result.put(info.getSkuId(), toSnapshot(info));
                }
            }
            return result;
        } catch (RpcException e) {
            log.warn("[CART][RPC] 商品目录查询失败，skuIds={}，降级为空结果: {}", ids, e.getMessage());
            return Collections.emptyMap();
        }
    }

    private ProductSkuSnapshot toSnapshot(ProductSkuSnapshotRpcInfo info) {
        return new ProductSkuSnapshot(
                info.getSkuId(),
                info.getSpuId(),
                info.getTenantId(),
                info.getShopId(),
                info.getSkuName(),
                info.getSpecJson(),
                info.getSalePrice(),
                info.getCurrency(),
                info.getSkuStatus(),
                info.getSpuName(),
                info.getMainImage(),
                info.getSpuStatus(),
                info.getSpuTenantId(),
                info.getSpuShopId());
    }
}
