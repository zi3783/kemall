package com.kemall.product.query.adapter.rpc;

import com.kemall.product.api.rpc.ProductCatalogRpcService;
import com.kemall.product.api.rpc.ProductSkuSnapshotRpcInfo;
import com.kemall.product.query.application.service.SkuSnapshotQueryAppService;
import com.kemall.product.query.application.view.SkuSnapshot;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

/**
 * 商品目录 RPC Provider 适配器（query 限界上下文入口层）。
 *
 * <p>与 {@code query.controller.PlatformSpuController}（HTTP 入口）对称，
 * 只做协议适配：接收 RPC DTO → 调 {@link SkuSnapshotQueryAppService}（application 层）
 * → 将内部 {@link SkuSnapshot} view 映射成对外契约 {@link ProductSkuSnapshotRpcInfo}。</p>
 *
 * <p>业务编排（SKU + SPU 聚合、失效判定）全部在 AppService，
 * 这里禁止依赖 domain model 或 mapper。</p>
 */
@DubboService(interfaceClass = ProductCatalogRpcService.class)
@RequiredArgsConstructor
public class ProductCatalogRpcServiceImpl implements ProductCatalogRpcService {

    private final SkuSnapshotQueryAppService skuSnapshotQueryAppService;

    @Override
    public List<ProductSkuSnapshotRpcInfo> batchGetSkuSnapshots(List<Long> skuIds) {
        // 硬性上限：防 consumer 一次性塞数千条打爆 provider JVM
        if (skuIds != null && skuIds.size() > 200) {
            throw new IllegalArgumentException("skuIds exceed limit 200");
        }
        List<SkuSnapshot> snapshots = skuSnapshotQueryAppService.batchGetSkuSnapshots(skuIds);
        return snapshots.stream()
                .map(this::toRpcInfo)
                .toList();
    }

    private ProductSkuSnapshotRpcInfo toRpcInfo(SkuSnapshot s) {
        return ProductSkuSnapshotRpcInfo.builder()
                .skuId(s.skuId())
                .spuId(s.spuId())
                .tenantId(s.tenantId())
                .shopId(s.shopId())
                .skuName(s.skuName())
                .specJson(s.specJson())
                .salePrice(s.salePrice())
                .currency(s.currency())
                .skuStatus(s.skuStatus())
                .spuName(s.spuName())
                .mainImage(s.mainImage())
                .spuStatus(s.spuStatus())
                .spuTenantId(s.spuTenantId())
                .spuShopId(s.spuShopId())
                .categoryId(s.categoryId())
                .brandId(s.brandId())
                .saleMode(s.saleMode())
                .build();
    }
}
