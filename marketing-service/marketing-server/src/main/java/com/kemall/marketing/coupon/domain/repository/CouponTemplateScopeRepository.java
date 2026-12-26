package com.kemall.marketing.coupon.domain.repository;

import com.kemall.marketing.coupon.domain.model.CouponTemplateScope;

import java.util.List;

/**
 * 优惠券适用范围仓储接口。
 */
public interface CouponTemplateScopeRepository {

    /** 按模板ID查询所有范围。 */
    List<CouponTemplateScope> findByTemplateId(long tenantId, long templateId);

    /** 批量按模板ID查询范围（营销计算预加载，避免 N+1）。 */
    List<CouponTemplateScope> findByTemplateIds(long tenantId, java.util.Collection<Long> templateIds);

    /**
     * 全量覆盖指定模板的适用范围（先删后插，调用方需保证模板处于 DRAFT）。
     */
    void replaceByTemplateId(long tenantId, long templateId, List<CouponTemplateScope> scopes);
}
