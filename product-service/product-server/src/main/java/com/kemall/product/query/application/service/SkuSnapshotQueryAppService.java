package com.kemall.product.query.application.service;

import com.kemall.product.query.application.view.SkuSnapshot;
import com.kemall.product.sku.domain.model.Sku;
import com.kemall.product.sku.domain.repository.SkuRepository;
import com.kemall.product.spu.domain.model.ProductSpu;
import com.kemall.product.spu.domain.model.SpuCategoryLink;
import com.kemall.product.spu.domain.repository.SpuCategoryRepository;
import com.kemall.product.spu.domain.repository.SpuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * SKU 快照查询应用服务。
 *
 * <p>RPC Provider（{@code query.adapter.rpc}）与后续 HTTP 批量查询接口都复用本服务；
 * 入口适配器只负责协议转换，业务编排（组合 SKU + SPU）集中在这里。</p>
 */
@Service
@RequiredArgsConstructor
public class SkuSnapshotQueryAppService {

    private final SkuRepository skuRepository;

    private final SpuRepository spuRepository;

    private final SpuCategoryRepository spuCategoryRepository;

    /**
     * 按 SKU ID 批量查询商品快照。
     *
     * <p>已删除或不存在的 SKU 不出现在返回结果中；调用方据此判定失效。</p>
     *
     * @param skuIds SKU ID 集合，建议单次不超过 200
     */
    public List<SkuSnapshot> batchGetSkuSnapshots(Collection<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return List.of();
        }

        List<Sku> skus = skuRepository.findByIdsGlobal(skuIds);
        if (skus.isEmpty()) {
            return List.of();
        }

        // 批量查 SPU（distinct，SKU 可能同属一个 SPU）
        List<Long> spuIds = skus.stream()
                .map(Sku::getSpuId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, ProductSpu> spuMap = spuIds.isEmpty()
                ? Collections.emptyMap()
                : spuRepository.findByIdsGlobal(spuIds).stream()
                        .collect(Collectors.toMap(ProductSpu::getId, Function.identity(), (a, b) -> a));

        // 批量查 SPU 主类目（category_type 升序 → sort_no 升序 → id 升序，取每个 SPU 首条）
        Map<Long, Long> categoryBySpu = spuIds.isEmpty()
                ? Collections.emptyMap()
                : categoryBySpu(spuCategoryRepository.findBySpuIdsGlobal(spuIds));

        return skus.stream()
                .map(sku -> toSnapshot(sku, spuMap.get(sku.getSpuId()), categoryBySpu.get(sku.getSpuId())))
                .toList();
    }

    private Map<Long, Long> categoryBySpu(List<SpuCategoryLink> links) {
        Map<Long, Long> result = new HashMap<>(links.size() * 2);
        for (SpuCategoryLink link : links) {
            if (link.getSpuId() != null && link.getCategoryId() != null) {
                result.putIfAbsent(link.getSpuId(), link.getCategoryId());
            }
        }
        return result;
    }

    private SkuSnapshot toSnapshot(Sku sku, ProductSpu spu, Long categoryId) {
        return new SkuSnapshot(
                sku.getId(),
                sku.getSpuId(),
                sku.getTenantId(),
                sku.getShopId(),
                sku.getSkuName(),
                sku.getSpecJson(),
                sku.getSalePrice(),
                sku.getCurrency(),
                sku.getStatus(),
                spu == null ? null : spu.getSpuName(),
                spu == null ? null : spu.getMainImage(),
                spu == null ? null : spu.getProductStatus(),
                spu == null ? null : spu.getTenantId(),
                spu == null ? null : spu.getShopId(),
                categoryId,
                spu == null ? null : spu.getBrandId(),
                sku.getSaleMode() == null ? 1 : sku.getSaleMode());
    }
}
