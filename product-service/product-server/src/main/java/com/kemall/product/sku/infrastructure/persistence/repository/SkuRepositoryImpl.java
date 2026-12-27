package com.kemall.product.sku.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.sku.domain.model.Sku;
import com.kemall.product.sku.domain.repository.SkuRepository;
import com.kemall.product.sku.infrastructure.persistence.entity.ProductSkuPO;
import com.kemall.product.sku.infrastructure.persistence.mapper.ProductSkuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * SKU 仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class SkuRepositoryImpl implements SkuRepository {

    private final ProductSkuMapper skuMapper;

    @Override
    public List<Sku> findBySpuId(long tenantId, long shopId, Long spuId, Integer status, String keyword) {
        var query = Wrappers.<ProductSkuPO>lambdaQuery()
                .eq(ProductSkuPO::getTenantId, tenantId)
                .eq(ProductSkuPO::getShopId, shopId)
                .eq(ProductSkuPO::getSpuId, spuId)
                .eq(status != null, ProductSkuPO::getStatus, status);
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            query.and(wrapper -> wrapper.like(ProductSkuPO::getSkuCode, trimmed)
                    .or()
                    .like(ProductSkuPO::getSkuName, trimmed)
                    .or()
                    .like(ProductSkuPO::getBarcode, trimmed));
        }
        return skuMapper.selectList(query
                        .orderByAsc(ProductSkuPO::getCreatedAt)
                        .orderByAsc(ProductSkuPO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<Sku> findByIdInScope(long tenantId, long shopId, Long spuId, Long id) {
        return Optional.ofNullable(skuMapper.selectOne(Wrappers.<ProductSkuPO>lambdaQuery()
                        .eq(ProductSkuPO::getId, id)
                        .eq(ProductSkuPO::getTenantId, tenantId)
                        .eq(ProductSkuPO::getShopId, shopId)
                        .eq(ProductSkuPO::getSpuId, spuId)))
                .map(this::toDomain);
    }

    @Override
    public List<Sku> findByIdsGlobal(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return skuMapper.selectBatchIds(ids).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<Long> findSpuIdsBySkuCode(long tenantId, long shopId, String skuCode) {
        return skuMapper.selectList(Wrappers.<ProductSkuPO>lambdaQuery()
                        .select(ProductSkuPO::getSpuId)
                        .eq(ProductSkuPO::getTenantId, tenantId)
                        .eq(ProductSkuPO::getShopId, shopId)
                        .like(ProductSkuPO::getSkuCode, skuCode.trim()))
                .stream()
                .map(ProductSkuPO::getSpuId)
                .distinct()
                .toList();
    }

    @Override
    public List<Long> findSpuIdsBySkuCodeGlobal(String skuCode) {
        return skuMapper.selectList(Wrappers.<ProductSkuPO>lambdaQuery()
                        .select(ProductSkuPO::getSpuId)
                        .like(ProductSkuPO::getSkuCode, skuCode.trim()))
                .stream()
                .map(ProductSkuPO::getSpuId)
                .distinct()
                .toList();
    }

    @Override
    public boolean existsByCode(long tenantId, long shopId, String skuCode, Long excludeId) {
        Long total = skuMapper.selectCount(Wrappers.<ProductSkuPO>lambdaQuery()
                .eq(ProductSkuPO::getTenantId, tenantId)
                .eq(ProductSkuPO::getShopId, shopId)
                .eq(ProductSkuPO::getSkuCode, skuCode)
                .ne(excludeId != null, ProductSkuPO::getId, excludeId));
        return total != null && total > 0;
    }

    @Override
    public long countByBarcode(long tenantId, long shopId, String barcode, Long excludeId) {
        Long total = skuMapper.selectCount(Wrappers.<ProductSkuPO>lambdaQuery()
                .eq(ProductSkuPO::getTenantId, tenantId)
                .eq(ProductSkuPO::getShopId, shopId)
                .eq(ProductSkuPO::getBarcode, barcode)
                .ne(excludeId != null, ProductSkuPO::getId, excludeId));
        return total == null ? 0L : total;
    }

    @Override
    public void insert(Sku sku) {
        ProductSkuPO po = new ProductSkuPO();
        po.setId(sku.getId() == null ? IdWorker.getId() : sku.getId());
        po.setTenantId(sku.getTenantId());
        po.setShopId(sku.getShopId());
        po.setSpuId(sku.getSpuId());
        po.setSkuCode(sku.getSkuCode());
        po.setSkuName(sku.getSkuName());
        po.setBarcode(sku.getBarcode());
        po.setSpecJson(sku.getSpecJson());
        po.setSpecHash(sku.getSpecHash());
        po.setSalePrice(sku.getSalePrice());
        po.setMarketPrice(sku.getMarketPrice());
        po.setCostPrice(sku.getCostPrice());
        po.setCurrency(sku.getCurrency());
        po.setWeightGram(sku.getWeightGram());
        po.setStatus(sku.getStatus());
        po.setSaleMode(sku.getSaleMode() == null ? Sku.SALE_MODE_NORMAL : sku.getSaleMode());
        po.setDeleted(0);
        skuMapper.insert(po);
        sku.setId(po.getId());
        sku.setCreatedAt(po.getCreatedAt());
        sku.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public void updateBasic(Sku sku) {
        skuMapper.update(null, Wrappers.<ProductSkuPO>lambdaUpdate()
                .eq(ProductSkuPO::getId, sku.getId())
                .eq(ProductSkuPO::getTenantId, sku.getTenantId())
                .eq(ProductSkuPO::getShopId, sku.getShopId())
                .set(ProductSkuPO::getSkuName, sku.getSkuName())
                .set(ProductSkuPO::getBarcode, sku.getBarcode())
                .set(ProductSkuPO::getSalePrice, sku.getSalePrice())
                .set(ProductSkuPO::getMarketPrice, sku.getMarketPrice())
                .set(ProductSkuPO::getCostPrice, sku.getCostPrice())
                .set(ProductSkuPO::getCurrency, sku.getCurrency())
                .set(ProductSkuPO::getWeightGram, sku.getWeightGram()));
    }

    @Override
    public void updateSpec(Long id, String specJson, String specHash) {
        skuMapper.update(null, Wrappers.<ProductSkuPO>lambdaUpdate()
                .eq(ProductSkuPO::getId, id)
                .set(ProductSkuPO::getSpecJson, specJson)
                .set(ProductSkuPO::getSpecHash, specHash));
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        skuMapper.update(null, Wrappers.<ProductSkuPO>lambdaUpdate()
                .eq(ProductSkuPO::getId, id)
                .set(ProductSkuPO::getStatus, status));
    }

    @Override
    public void softDelete(Long id) {
        skuMapper.deleteById(id);
    }

    private Sku toDomain(ProductSkuPO po) {
        if (po == null) {
            return null;
        }
        return Sku.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .spuId(po.getSpuId())
                .skuCode(po.getSkuCode())
                .skuName(po.getSkuName())
                .barcode(po.getBarcode())
                .specJson(po.getSpecJson())
                .specHash(po.getSpecHash())
                .salePrice(po.getSalePrice())
                .marketPrice(po.getMarketPrice())
                .costPrice(po.getCostPrice())
                .currency(po.getCurrency())
                .weightGram(po.getWeightGram())
                .status(po.getStatus())
                .saleMode(po.getSaleMode())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
