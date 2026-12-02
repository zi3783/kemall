package com.kemall.product.media.domain.repository;

import com.kemall.product.media.domain.model.ProductMedia;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 商品媒体仓储端口。
 */
public interface MediaRepository {

    List<ProductMedia> findBySpuId(long tenantId, long shopId, Long spuId,
                                   Integer mediaUsage, Integer mediaType);

    Optional<ProductMedia> findByIdInScope(long tenantId, long shopId, Long spuId, Long id);

    /** 查询同 SPU 下除指定媒体外的主图 ID（用于自动替换）。 */
    List<Long> findOtherMainImageIds(long tenantId, long shopId, Long spuId, Long excludeId);

    long countBySpuId(long tenantId, long shopId, Long spuId);

    void insert(ProductMedia media);

    void update(Long id, Integer mediaType, Integer mediaUsage, String mediaUrl,
                String thumbnailUrl, Integer sortNo);

    void updateSortNo(Long id, Integer sortNo);

    void deleteById(Long id);

    void deleteByIds(Collection<Long> ids);
}
