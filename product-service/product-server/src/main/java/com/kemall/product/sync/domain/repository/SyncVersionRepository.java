package com.kemall.product.sync.domain.repository;

import java.util.Collection;

/**
 * 商品同步版本仓储端口。
 *
 * <p>写入即产生一次 ES 同步事件，必须在业务写操作所在事务内调用。</p>
 */
public interface SyncVersionRepository {

    /** 单 SPU 版本 +1（不存在则初始化为 1）。 */
    void bump(long tenantId, long shopId, Long spuId);

    /** 批量版本 +1。 */
    void bumpAll(long tenantId, long shopId, Collection<Long> spuIds);

    /** 品牌变更：反查引用该品牌的全部 SPU 并批量 bump。 */
    void bumpByBrand(Long brandId);

    /** 分类变更：反查关联该分类的全部 SPU 并批量 bump。 */
    void bumpByCategory(Long categoryId);

    /** 属性变更：反查使用该属性的全部 SPU 并批量 bump。 */
    void bumpByAttribute(Long attributeId);
}
