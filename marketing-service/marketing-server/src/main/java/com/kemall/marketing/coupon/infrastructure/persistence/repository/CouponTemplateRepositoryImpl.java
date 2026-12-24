package com.kemall.marketing.coupon.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.result.PageResult;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.CouponTemplateStatus;
import com.kemall.marketing.coupon.domain.model.CouponType;
import com.kemall.marketing.coupon.domain.model.CouponValidType;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateRepository;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.CouponTemplatePO;
import com.kemall.marketing.coupon.infrastructure.persistence.mapper.CouponTemplateMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 优惠券模板仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class CouponTemplateRepositoryImpl implements CouponTemplateRepository {

    private final CouponTemplateMapper mapper;

    @Override
    public CouponTemplate save(CouponTemplate template) {
        CouponTemplatePO po = toPO(template);
        po.setId(template.getId() == null ? IdWorker.getId() : template.getId());
        mapper.insert(po);
        template.setId(po.getId());
        template.setCreatedAt(po.getCreatedAt());
        template.setUpdatedAt(po.getUpdatedAt());
        return template;
    }

    @Override
    public Optional<CouponTemplate> findByTemplateNo(long tenantId, long shopId, String templateNo) {
        return Optional.ofNullable(toDomain(mapper.findByTemplateNo(tenantId, shopId, templateNo)));
    }

    @Override
    public Optional<CouponTemplate> findByTemplateNoForUpdate(long tenantId, long shopId, String templateNo) {
        return Optional.ofNullable(toDomain(mapper.findByTemplateNoForUpdate(tenantId, shopId, templateNo)));
    }

    @Override
    public int updateStatus(long tenantId, long shopId, long id,
                            CouponTemplateStatus targetStatus, String expectedStatuses) {
        return mapper.updateStatus(tenantId, shopId, id, targetStatus.code(), expectedStatuses);
    }

    @Override
    public PageResult<CouponTemplate> page(long tenantId, long shopId,
                                           CouponType couponType, CouponTemplateStatus status,
                                           String templateName, int page, int size) {
        LambdaQueryWrapper<CouponTemplatePO> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CouponTemplatePO::getTenantId, tenantId)
                .eq(CouponTemplatePO::getShopId, shopId);
        if (couponType != null) {
            wrapper.eq(CouponTemplatePO::getCouponType, couponType.code());
        }
        if (status != null) {
            wrapper.eq(CouponTemplatePO::getStatus, status.code());
        }
        if (templateName != null && !templateName.isBlank()) {
            wrapper.like(CouponTemplatePO::getTemplateName, templateName);
        }
        wrapper.orderByDesc(CouponTemplatePO::getCreatedAt)
                .orderByDesc(CouponTemplatePO::getId);

        Long total = mapper.selectCount(wrapper);
        int offset = Math.max((page - 1) * size, 0);
        wrapper.last("LIMIT " + offset + ", " + Math.max(size, 1));

        var records = mapper.selectList(wrapper).stream().map(this::toDomain).toList();
        return PageResult.of(records, total == null ? 0L : total, page, size);
    }

    @Override
    public java.util.Map<Long, CouponTemplate> findByIds(long tenantId, java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return java.util.Map.of();
        }
        return mapper.findByIds(tenantId, ids).stream()
                .map(this::toDomain)
                .collect(java.util.stream.Collectors.toMap(CouponTemplate::getId, t -> t, (a, b) -> a));
    }

    @Override
    public Optional<CouponTemplate> findById(long tenantId, long id) {
        return Optional.ofNullable(toDomain(mapper.findById(tenantId, id)));
    }

    @Override
    public PageResult<CouponTemplate> pageAvailable(long tenantId, long shopId,
                                                    java.time.LocalDateTime now, int page, int size) {
        long total = mapper.countAvailable(tenantId, shopId, now);
        int safeSize = Math.max(size, 1);
        int offset = Math.max((page - 1) * safeSize, 0);
        var records = mapper.pageAvailable(tenantId, shopId, now, offset, safeSize)
                .stream().map(this::toDomain).toList();
        return PageResult.of(records, total, page, safeSize);
    }

    @Override
    public int increaseIssuedCount(long tenantId, long shopId, long id, java.time.LocalDateTime now) {
        return mapper.increaseIssuedCount(tenantId, shopId, id, now);
    }

    private CouponTemplatePO toPO(CouponTemplate t) {
        CouponTemplatePO po = new CouponTemplatePO();
        po.setId(t.getId());
        po.setTenantId(t.getTenantId());
        po.setShopId(t.getShopId());
        po.setTemplateNo(t.getTemplateNo());
        po.setTemplateName(t.getTemplateName());
        po.setCouponType(t.getCouponType() == null ? null : t.getCouponType().code());
        po.setThresholdAmount(t.getThresholdAmount());
        po.setDiscountAmount(t.getDiscountAmount());
        po.setDiscountRate(t.getDiscountRate());
        po.setMaxDiscountAmount(t.getMaxDiscountAmount());
        po.setTotalCount(t.getTotalCount());
        po.setIssuedCount(t.getIssuedCount());
        po.setPerUserLimit(t.getPerUserLimit());
        po.setReceiveStartAt(t.getReceiveStartAt());
        po.setReceiveEndAt(t.getReceiveEndAt());
        po.setValidType(t.getValidType() == null ? null : t.getValidType().code());
        po.setValidStartAt(t.getValidStartAt());
        po.setValidEndAt(t.getValidEndAt());
        po.setValidDays(t.getValidDays());
        po.setStackable(t.isStackable() ? 1 : 0);
        po.setStatus(t.getStatus() == null ? null : t.getStatus().code());
        po.setDescription(t.getDescription());
        po.setCreatedAt(t.getCreatedAt());
        po.setUpdatedAt(t.getUpdatedAt());
        return po;
    }

    private CouponTemplate toDomain(CouponTemplatePO po) {
        if (po == null) {
            return null;
        }
        return CouponTemplate.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .templateNo(po.getTemplateNo())
                .templateName(po.getTemplateName())
                .couponType(CouponType.fromCode(po.getCouponType()))
                .thresholdAmount(nz(po.getThresholdAmount()))
                .discountAmount(nz(po.getDiscountAmount()))
                .discountRate(po.getDiscountRate() == null ? 0 : po.getDiscountRate())
                .maxDiscountAmount(nz(po.getMaxDiscountAmount()))
                .totalCount(po.getTotalCount() == null ? 0 : po.getTotalCount())
                .issuedCount(po.getIssuedCount() == null ? 0 : po.getIssuedCount())
                .perUserLimit(po.getPerUserLimit() == null ? 1 : po.getPerUserLimit())
                .receiveStartAt(po.getReceiveStartAt())
                .receiveEndAt(po.getReceiveEndAt())
                .validType(CouponValidType.fromCode(po.getValidType()))
                .validStartAt(po.getValidStartAt())
                .validEndAt(po.getValidEndAt())
                .validDays(po.getValidDays())
                .stackable(po.getStackable() != null && po.getStackable() == 1)
                .status(CouponTemplateStatus.fromCode(po.getStatus()))
                .description(po.getDescription())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
