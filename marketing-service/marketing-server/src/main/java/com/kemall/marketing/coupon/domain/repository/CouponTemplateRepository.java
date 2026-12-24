package com.kemall.marketing.coupon.domain.repository;

import com.kemall.common.contract.result.PageResult;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.CouponTemplateStatus;
import com.kemall.marketing.coupon.domain.model.CouponType;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * 优惠券模板仓储接口。
 */
public interface CouponTemplateRepository {

    CouponTemplate save(CouponTemplate template);

    Optional<CouponTemplate> findByTemplateNo(long tenantId, long shopId, String templateNo);

    /** 行锁，用于编辑/状态变更。 */
    Optional<CouponTemplate> findByTemplateNoForUpdate(long tenantId, long shopId, String templateNo);

    /**
     * 条件状态迁移，返回影响行数；0 表示并发冲突。
     */
    int updateStatus(long tenantId, long shopId, long id,
                     CouponTemplateStatus targetStatus, String expectedStatuses);

    /**
     * 分页查询。
     */
    PageResult<CouponTemplate> page(long tenantId, long shopId,
                                    CouponType couponType, CouponTemplateStatus status,
                                    String templateName, int page, int size);

    /** 批量按 ID 加载模板（租户内），用于用户券列表批量补齐模板信息。 */
    Map<Long, CouponTemplate> findByIds(long tenantId, Collection<Long> ids);

    /** 按 ID 加载单个模板（租户内，不限店铺）。 */
    Optional<CouponTemplate> findById(long tenantId, long id);

    /** 分页查询当前店铺可领取券（ACTIVE + 领取窗口内 + 有余量）。 */
    PageResult<CouponTemplate> pageAvailable(long tenantId, long shopId, LocalDateTime now, int page, int size);

    /**
     * 原子扣减库存：仅当 ACTIVE、窗口内、余量充足时 issued_count+1，返回影响行数。
     */
    int increaseIssuedCount(long tenantId, long shopId, long id, LocalDateTime now);
}
