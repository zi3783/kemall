package com.kemall.marketing.coupon.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.activity.domain.model.IncludeFlag;
import com.kemall.marketing.activity.domain.model.ScopeType;
import com.kemall.marketing.coupon.domain.model.CouponTemplateScope;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateScopeRepository;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.CouponTemplateScopePO;
import com.kemall.marketing.coupon.infrastructure.persistence.mapper.CouponTemplateScopeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 优惠券适用范围仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class CouponTemplateScopeRepositoryImpl implements CouponTemplateScopeRepository {

    private final CouponTemplateScopeMapper mapper;

    @Override
    public List<CouponTemplateScope> findByTemplateId(long tenantId, long templateId) {
        return mapper.findByTemplateId(tenantId, templateId)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<CouponTemplateScope> findByTemplateIds(long tenantId, java.util.Collection<Long> templateIds) {
        if (templateIds == null || templateIds.isEmpty()) {
            return List.of();
        }
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<CouponTemplateScopePO> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
        wrapper.eq(CouponTemplateScopePO::getTenantId, tenantId)
                .in(CouponTemplateScopePO::getTemplateId, templateIds)
                .orderByAsc(CouponTemplateScopePO::getId);
        return mapper.selectList(wrapper).stream().map(this::toDomain).toList();
    }

    @Override
    public void replaceByTemplateId(long tenantId, long templateId, List<CouponTemplateScope> scopes) {
        mapper.deleteByTemplateId(tenantId, templateId);
        if (scopes != null && !scopes.isEmpty()) {
            List<CouponTemplateScopePO> pos = scopes.stream()
                    .map(s -> {
                        CouponTemplateScopePO po = toPO(s);
                        po.setId(s.getId() == null ? IdWorker.getId() : s.getId());
                        s.setId(po.getId());
                        return po;
                    })
                    .toList();
            mapper.batchInsert(pos);
        }
    }

    private CouponTemplateScopePO toPO(CouponTemplateScope s) {
        CouponTemplateScopePO po = new CouponTemplateScopePO();
        po.setId(s.getId());
        po.setTenantId(s.getTenantId());
        po.setShopId(s.getShopId());
        po.setTemplateId(s.getTemplateId());
        po.setScopeType(s.getScopeType() == null ? null : s.getScopeType().code());
        po.setTargetId(s.getTargetId());
        po.setIncludeFlag(s.getIncludeFlag() == IncludeFlag.INCLUDE ? 1 : 0);
        return po;
    }

    private CouponTemplateScope toDomain(CouponTemplateScopePO po) {
        if (po == null) {
            return null;
        }
        return CouponTemplateScope.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .templateId(nz(po.getTemplateId()))
                .scopeType(ScopeType.fromCode(po.getScopeType()))
                .targetId(nz(po.getTargetId()))
                .includeFlag(po.getIncludeFlag() != null && po.getIncludeFlag() == 1 ? IncludeFlag.INCLUDE : IncludeFlag.EXCLUDE)
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
