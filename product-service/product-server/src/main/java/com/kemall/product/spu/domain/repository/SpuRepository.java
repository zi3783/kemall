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

    /** 平台视角按 ID 查询（不限租户/店铺）。 */
    Optional<ProductSpu> findByIdGlobal(Long id);

    /** 平台视角按 ID 批量查询（不限租户/店铺，已删除的自动排除）。 */
    List<ProductSpu> findByIdsGlobal(Collection<Long> ids);

    List<ProductSpu> findPage(SpuQueryCriteria criteria, long offset, int size);

    long count(SpuQueryCriteria criteria);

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
