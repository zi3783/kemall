package com.kemall.product.media.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.media.domain.model.ProductMedia;
import com.kemall.product.media.domain.repository.MediaRepository;
import com.kemall.product.media.infrastructure.persistence.entity.ProductMediaPO;
import com.kemall.product.media.infrastructure.persistence.mapper.ProductMediaMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 商品媒体仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class MediaRepositoryImpl implements MediaRepository {

    private final ProductMediaMapper mediaMapper;

    @Override
    public List<ProductMedia> findBySpuId(long tenantId, long shopId, Long spuId,
                                          Integer mediaUsage, Integer mediaType) {
        return mediaMapper.selectList(Wrappers.<ProductMediaPO>lambdaQuery()
                        .eq(ProductMediaPO::getTenantId, tenantId)
                        .eq(ProductMediaPO::getShopId, shopId)
                        .eq(ProductMediaPO::getSpuId, spuId)
                        .eq(mediaUsage != null, ProductMediaPO::getMediaUsage, mediaUsage)
                        .eq(mediaType != null, ProductMediaPO::getMediaType, mediaType)
                        .orderByAsc(ProductMediaPO::getMediaUsage)
                        .orderByAsc(ProductMediaPO::getSortNo)
                        .orderByAsc(ProductMediaPO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<ProductMedia> findByIdInScope(long tenantId, long shopId, Long spuId, Long id) {
        return Optional.ofNullable(mediaMapper.selectOne(Wrappers.<ProductMediaPO>lambdaQuery()
                        .eq(ProductMediaPO::getId, id)
                        .eq(ProductMediaPO::getTenantId, tenantId)
                        .eq(ProductMediaPO::getShopId, shopId)
                        .eq(ProductMediaPO::getSpuId, spuId)))
                .map(this::toDomain);
    }

    @Override
    public List<Long> findOtherMainImageIds(long tenantId, long shopId, Long spuId, Long excludeId) {
        return mediaMapper.selectList(Wrappers.<ProductMediaPO>lambdaQuery()
                        .select(ProductMediaPO::getId)
                        .eq(ProductMediaPO::getTenantId, tenantId)
                        .eq(ProductMediaPO::getShopId, shopId)
                        .eq(ProductMediaPO::getSpuId, spuId)
                        .eq(ProductMediaPO::getMediaUsage, 1)
                        .ne(ProductMediaPO::getId, excludeId))
                .stream()
                .map(ProductMediaPO::getId)
                .toList();
    }

    @Override
    public long countBySpuId(long tenantId, long shopId, Long spuId) {
        Long total = mediaMapper.selectCount(Wrappers.<ProductMediaPO>lambdaQuery()
                .eq(ProductMediaPO::getTenantId, tenantId)
                .eq(ProductMediaPO::getShopId, shopId)
                .eq(ProductMediaPO::getSpuId, spuId));
        return total == null ? 0L : total;
    }

    @Override
    public void insert(ProductMedia media) {
        ProductMediaPO po = new ProductMediaPO();
        po.setId(media.getId() == null ? IdWorker.getId() : media.getId());
        po.setTenantId(media.getTenantId());
        po.setShopId(media.getShopId());
        po.setSpuId(media.getSpuId());
        po.setSkuId(media.getSkuId());
        po.setMediaType(media.getMediaType());
        po.setMediaUsage(media.getMediaUsage());
        po.setMediaUrl(media.getMediaUrl());
        po.setThumbnailUrl(media.getThumbnailUrl());
        po.setSortNo(media.getSortNo());
        po.setDeleted(0);
        po.setCreatedAt(LocalDateTime.now());
        mediaMapper.insert(po);
        media.setId(po.getId());
        media.setCreatedAt(po.getCreatedAt());
    }

    @Override
    public void update(Long id, Integer mediaType, Integer mediaUsage, String mediaUrl,
                       String thumbnailUrl, Integer sortNo) {
        mediaMapper.update(null, Wrappers.<ProductMediaPO>lambdaUpdate()
                .eq(ProductMediaPO::getId, id)
                .set(ProductMediaPO::getMediaType, mediaType)
                .set(ProductMediaPO::getMediaUsage, mediaUsage)
                .set(ProductMediaPO::getMediaUrl, mediaUrl)
                .set(ProductMediaPO::getThumbnailUrl, thumbnailUrl)
                .set(ProductMediaPO::getSortNo, sortNo));
    }

    @Override
    public void updateSortNo(Long id, Integer sortNo) {
        mediaMapper.update(null, Wrappers.<ProductMediaPO>lambdaUpdate()
                .eq(ProductMediaPO::getId, id)
                .set(ProductMediaPO::getSortNo, sortNo));
    }

    @Override
    public void deleteById(Long id) {
        mediaMapper.deleteById(id);
    }

    @Override
    public void deleteByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        mediaMapper.deleteBatchIds(ids);
    }

    private ProductMedia toDomain(ProductMediaPO po) {
        if (po == null) {
            return null;
        }
        return ProductMedia.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .spuId(po.getSpuId())
                .skuId(po.getSkuId())
                .mediaType(po.getMediaType())
                .mediaUsage(po.getMediaUsage())
                .mediaUrl(po.getMediaUrl())
                .thumbnailUrl(po.getThumbnailUrl())
                .sortNo(po.getSortNo())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
