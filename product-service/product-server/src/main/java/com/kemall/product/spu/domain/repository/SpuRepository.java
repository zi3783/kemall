package com.kemall.product.spu.domain.repository;

import com.kemall.product.spu.domain.model.ProductSpu;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * SPU 仓储端口。
 */
public interface SpuRepository {

    Optional<ProductSpu> findByIdInScope(long tenantId, long shopId, Long id);

    List<ProductSpu> findPage(long tenantId, long shopId, String keyword, Integer status, Long brandId,
                              Collection<Long> spuIds, long offset, int size);

    long count(long tenantId, long shopId, String keyword, Integer status, Long brandId,
               Collection<Long> spuIds);

    boolean existsByCode(long tenantId, long shopId, String spuCode, Long excludeId);

    void insert(ProductSpu spu);

    /**
     * 手动乐观锁更新基础资料。
     *
     * @return 受影响行数；0 表示版本冲突或记录不存在
     */
    int updateBasic(ProductSpu spu, int expectedVersion);

    /** 更新状态与发布时间。 */
    void updateStatus(Long id, int status, java.time.LocalDateTime publishedAt);

    void softDelete(Long id);
}
