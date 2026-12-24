package com.kemall.marketing.coupon.domain.repository;

import com.kemall.common.contract.result.PageResult;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.CouponTemplateStatus;
import com.kemall.marketing.coupon.domain.model.CouponType;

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
}
