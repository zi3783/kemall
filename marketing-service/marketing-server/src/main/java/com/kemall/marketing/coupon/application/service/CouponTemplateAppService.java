package com.kemall.marketing.coupon.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.result.PageResult;
import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import com.kemall.marketing.activity.domain.model.IncludeFlag;
import com.kemall.marketing.activity.domain.model.ScopeType;
import com.kemall.marketing.coupon.application.command.CouponScopeItem;
import com.kemall.marketing.coupon.application.command.CouponTemplateFields;
import com.kemall.marketing.coupon.application.command.CreateCouponTemplateCommand;
import com.kemall.marketing.coupon.application.command.SaveCouponScopeCommand;
import com.kemall.marketing.coupon.application.command.UpdateCouponTemplateCommand;
import com.kemall.marketing.coupon.application.dto.CouponScopeResp;
import com.kemall.marketing.coupon.application.dto.CouponTemplateDetailResp;
import com.kemall.marketing.coupon.application.dto.CouponTemplateResp;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.CouponTemplateScope;
import com.kemall.marketing.coupon.domain.model.CouponTemplateStatus;
import com.kemall.marketing.coupon.domain.model.CouponType;
import com.kemall.marketing.coupon.domain.model.CouponValidType;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateRepository;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateScopeRepository;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 优惠券模板应用服务。
 *
 * <p>作用域：租户级 shopId=0，店铺级 shopId=登录店铺 ID。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponTemplateAppService {

    private final CouponTemplateRepository templateRepository;
    private final CouponTemplateScopeRepository scopeRepository;

    // ==================== 1. 创建模板 ====================

    @Transactional(rollbackFor = Exception.class)
    public CouponTemplateResp create(CreateCouponTemplateCommand cmd) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        validateTemplateFields(cmd);

        // 名称同作用域唯一性
        long nameCount = templateRepository.page(tenantId, shopId, null, null,
                cmd.getTemplateName(), 1, 1).getTotal();
        if (nameCount > 0) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NAME_DUPLICATE,
                    Map.of("templateName", cmd.getTemplateName()));
        }

        long id = IdWorker.getId();
        String templateNo = "CP" + id;

        CouponTemplate template = CouponTemplate.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .templateNo(templateNo)
                .templateName(cmd.getTemplateName())
                .couponType(cmd.getCouponType())
                .thresholdAmount(cmd.getThresholdAmount())
                .discountAmount(cmd.getDiscountAmount())
                .discountRate(cmd.getDiscountRate())
                .maxDiscountAmount(cmd.getMaxDiscountAmount())
                .totalCount(cmd.getTotalCount())
                .issuedCount(0)
                .perUserLimit(cmd.getPerUserLimit())
                .receiveStartAt(cmd.getReceiveStartAt())
                .receiveEndAt(cmd.getReceiveEndAt())
                .validType(cmd.getValidType())
                .validStartAt(cmd.getValidStartAt())
                .validEndAt(cmd.getValidEndAt())
                .validDays(cmd.getValidDays())
                .stackable(cmd.isStackable())
                .status(CouponTemplateStatus.DRAFT)
                .description(cmd.getDescription())
                .build();

        templateRepository.save(template);
        return toResp(template);
    }

    // ==================== 2. 编辑模板 ====================

    @Transactional(rollbackFor = Exception.class)
    public CouponTemplateResp update(String templateNo, UpdateCouponTemplateCommand cmd) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        CouponTemplate template = templateRepository.findByTemplateNoForUpdate(tenantId, shopId, templateNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND,
                        Map.of("templateNo", templateNo)));

        if (!template.isDraft()) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_STATUS_INVALID,
                    Map.of("templateNo", templateNo, "currentStatus", template.getStatus().name()));
        }

        validateTemplateFields(cmd);

        // 名称唯一性（排除自身）
        if (!cmd.getTemplateName().equals(template.getTemplateName())) {
            long nameCount = templateRepository.page(tenantId, shopId, null, null,
                    cmd.getTemplateName(), 1, 1).getTotal();
            if (nameCount > 0) {
                throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NAME_DUPLICATE,
                        Map.of("templateName", cmd.getTemplateName()));
            }
        }

        template.setTemplateName(cmd.getTemplateName());
        template.setCouponType(cmd.getCouponType());
        template.setThresholdAmount(cmd.getThresholdAmount());
        template.setDiscountAmount(cmd.getDiscountAmount());
        template.setDiscountRate(cmd.getDiscountRate());
        template.setMaxDiscountAmount(cmd.getMaxDiscountAmount());
        template.setTotalCount(cmd.getTotalCount());
        template.setPerUserLimit(cmd.getPerUserLimit());
        template.setReceiveStartAt(cmd.getReceiveStartAt());
        template.setReceiveEndAt(cmd.getReceiveEndAt());
        template.setValidType(cmd.getValidType());
        template.setValidStartAt(cmd.getValidStartAt());
        template.setValidEndAt(cmd.getValidEndAt());
        template.setValidDays(cmd.getValidDays());
        template.setStackable(cmd.isStackable());
        template.setDescription(cmd.getDescription());

        templateRepository.save(template);
        return toResp(template);
    }

    // ==================== 3. 配置适用范围 ====================

    @Transactional(rollbackFor = Exception.class)
    public void saveScope(String templateNo, SaveCouponScopeCommand cmd) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        CouponTemplate template = templateRepository.findByTemplateNoForUpdate(tenantId, shopId, templateNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND,
                        Map.of("templateNo", templateNo)));

        if (!template.isDraft()) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_STATUS_INVALID,
                    Map.of("templateNo", templateNo, "currentStatus", template.getStatus().name()));
        }

        for (CouponScopeItem item : cmd.getScopes()) {
            validateScope(item);
        }

        List<CouponTemplateScope> scopes = cmd.getScopes().stream()
                .map(item -> CouponTemplateScope.builder()
                        .tenantId(tenantId)
                        .shopId(shopId)
                        .templateId(template.getId())
                        .scopeType(item.getScopeType())
                        .targetId(item.getScopeType() == ScopeType.ALL_PRODUCTS ? 0L : item.getTargetId())
                        .includeFlag(item.getIncludeFlag())
                        .build())
                .toList();

        scopeRepository.replaceByTemplateId(tenantId, template.getId(), scopes);
    }

    // ==================== 4. 上架 / 下架 ====================

    /** 上架：DRAFT/PAUSED → ACTIVE */
    @Transactional(rollbackFor = Exception.class)
    public CouponTemplateResp enable(String templateNo) {
        return transitionStatus(templateNo, CouponTemplateStatus.ACTIVE,
                CouponTemplateStatus.DRAFT, CouponTemplateStatus.PAUSED);
    }

    /** 下架：ACTIVE → PAUSED */
    @Transactional(rollbackFor = Exception.class)
    public CouponTemplateResp disable(String templateNo) {
        return transitionStatus(templateNo, CouponTemplateStatus.PAUSED,
                CouponTemplateStatus.ACTIVE);
    }

    // ==================== 5. 结束 / 取消 ====================

    @Transactional(rollbackFor = Exception.class)
    public CouponTemplateResp end(String templateNo) {
        return transitionStatus(templateNo, CouponTemplateStatus.ENDED,
                CouponTemplateStatus.DRAFT, CouponTemplateStatus.ACTIVE, CouponTemplateStatus.PAUSED);
    }

    @Transactional(rollbackFor = Exception.class)
    public CouponTemplateResp cancel(String templateNo) {
        return transitionStatus(templateNo, CouponTemplateStatus.CANCELED,
                CouponTemplateStatus.DRAFT, CouponTemplateStatus.ACTIVE, CouponTemplateStatus.PAUSED);
    }

    // ==================== 6. 查询 ====================

    public PageResult<CouponTemplateResp> page(CouponType couponType, CouponTemplateStatus status,
                                               String templateName, int page, int size) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        PageResult<CouponTemplate> result = templateRepository.page(tenantId, shopId,
                couponType, status, templateName, page, size);
        List<CouponTemplateResp> records = result.getRecords().stream()
                .map(this::toResp)
                .toList();
        return PageResult.of(records, result.getTotal(), page, size);
    }

    public CouponTemplateDetailResp detail(String templateNo) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        CouponTemplate template = templateRepository.findByTemplateNo(tenantId, shopId, templateNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND,
                        Map.of("templateNo", templateNo)));

        List<CouponScopeResp> scopes = scopeRepository.findByTemplateId(tenantId, template.getId())
                .stream()
                .map(this::toScopeResp)
                .toList();

        return toDetailResp(template, scopes);
    }

    // ==================== 内部辅助 ====================

    private CouponTemplateResp transitionStatus(String templateNo, CouponTemplateStatus target,
                                                CouponTemplateStatus... expected) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        CouponTemplate template = templateRepository.findByTemplateNo(tenantId, shopId, templateNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND,
                        Map.of("templateNo", templateNo)));

        String expectedStatuses = java.util.Arrays.stream(expected)
                .map(CouponTemplateStatus::code)
                .map(String::valueOf)
                .collect(Collectors.joining(","));
        int affected = templateRepository.updateStatus(tenantId, shopId, template.getId(),
                target, expectedStatuses);
        if (affected == 0) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_STATUS_INVALID,
                    Map.of("templateNo", templateNo,
                            "currentStatus", template.getStatus().name(),
                            "targetStatus", target.name()));
        }
        template.setStatus(target);
        return toResp(template);
    }

    /**
     * 校验模板字段（券类型金额约束、领取时间、有效期）。
     */
    private void validateTemplateFields(CouponTemplateFields cmd) {
        // 领取时间
        if (!cmd.getReceiveEndAt().isAfter(cmd.getReceiveStartAt())) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_TIME_INVALID);
        }
        // 券类型金额约束
        switch (cmd.getCouponType()) {
            case FIXED -> {
                if (cmd.getThresholdAmount() != 0 || cmd.getDiscountAmount() <= 0 || cmd.getDiscountRate() != 0) {
                    throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_AMOUNT_INVALID,
                            Map.of("couponType", "FIXED"));
                }
            }
            case THRESHOLD -> {
                if (cmd.getThresholdAmount() <= 0 || cmd.getDiscountAmount() <= 0 || cmd.getDiscountRate() != 0) {
                    throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_AMOUNT_INVALID,
                            Map.of("couponType", "THRESHOLD"));
                }
            }
            case DISCOUNT -> {
                if (cmd.getDiscountRate() <= 0 || cmd.getDiscountRate() >= 10000
                        || cmd.getDiscountAmount() != 0 || cmd.getThresholdAmount() != 0) {
                    throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_AMOUNT_INVALID,
                            Map.of("couponType", "DISCOUNT"));
                }
            }
        }
        // 有效期
        if (cmd.getValidType() == CouponValidType.FIXED_PERIOD) {
            if (cmd.getValidStartAt() == null || cmd.getValidEndAt() == null
                    || !cmd.getValidEndAt().isAfter(cmd.getValidStartAt())
                    || cmd.getValidDays() != null) {
                throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_VALID_INVALID,
                        Map.of("validType", "FIXED_PERIOD"));
            }
        } else {
            if (cmd.getValidDays() == null || cmd.getValidDays() <= 0
                    || cmd.getValidStartAt() != null || cmd.getValidEndAt() != null) {
                throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_VALID_INVALID,
                        Map.of("validType", "AFTER_RECEIVE"));
            }
        }
    }

    private void validateScope(CouponScopeItem item) {
        if (item.getScopeType() == ScopeType.ALL_PRODUCTS) {
            if (item.getTargetId() != 0 || item.getIncludeFlag() != IncludeFlag.INCLUDE) {
                throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_SCOPE_INVALID,
                        Map.of("scopeType", "ALL_PRODUCTS"));
            }
        } else {
            if (item.getTargetId() <= 0) {
                throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_SCOPE_INVALID,
                        Map.of("scopeType", item.getScopeType().name()));
            }
        }
    }

    private static long requiredTenantId(LoginUser user) {
        if (user.getTenantId() == null) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND,
                    Map.of("reason", "租户上下文缺失"));
        }
        return user.getTenantId();
    }

    private static long resolveShopId(LoginUser user) {
        return user.getShopId() == null ? 0L : user.getShopId();
    }

    private CouponTemplateResp toResp(CouponTemplate t) {
        CouponTemplateResp resp = new CouponTemplateResp();
        resp.setId(t.getId());
        resp.setTemplateNo(t.getTemplateNo());
        resp.setTemplateName(t.getTemplateName());
        resp.setCouponType(t.getCouponType().code());
        resp.setThresholdAmount(t.getThresholdAmount());
        resp.setDiscountAmount(t.getDiscountAmount());
        resp.setDiscountRate(t.getDiscountRate());
        resp.setMaxDiscountAmount(t.getMaxDiscountAmount());
        resp.setTotalCount(t.getTotalCount());
        resp.setIssuedCount(t.getIssuedCount());
        resp.setPerUserLimit(t.getPerUserLimit());
        resp.setReceiveStartAt(t.getReceiveStartAt());
        resp.setReceiveEndAt(t.getReceiveEndAt());
        resp.setValidType(t.getValidType().code());
        resp.setValidStartAt(t.getValidStartAt());
        resp.setValidEndAt(t.getValidEndAt());
        resp.setValidDays(t.getValidDays());
        resp.setStackable(t.isStackable());
        resp.setStatus(t.getStatus().code());
        resp.setDescription(t.getDescription());
        resp.setCreatedAt(t.getCreatedAt());
        return resp;
    }

    private CouponTemplateDetailResp toDetailResp(CouponTemplate t, List<CouponScopeResp> scopes) {
        CouponTemplateDetailResp resp = new CouponTemplateDetailResp();
        resp.setId(t.getId());
        resp.setTemplateNo(t.getTemplateNo());
        resp.setTemplateName(t.getTemplateName());
        resp.setCouponType(t.getCouponType().code());
        resp.setThresholdAmount(t.getThresholdAmount());
        resp.setDiscountAmount(t.getDiscountAmount());
        resp.setDiscountRate(t.getDiscountRate());
        resp.setMaxDiscountAmount(t.getMaxDiscountAmount());
        resp.setTotalCount(t.getTotalCount());
        resp.setIssuedCount(t.getIssuedCount());
        resp.setPerUserLimit(t.getPerUserLimit());
        resp.setReceiveStartAt(t.getReceiveStartAt());
        resp.setReceiveEndAt(t.getReceiveEndAt());
        resp.setValidType(t.getValidType().code());
        resp.setValidStartAt(t.getValidStartAt());
        resp.setValidEndAt(t.getValidEndAt());
        resp.setValidDays(t.getValidDays());
        resp.setStackable(t.isStackable());
        resp.setStatus(t.getStatus().code());
        resp.setDescription(t.getDescription());
        resp.setCreatedAt(t.getCreatedAt());
        resp.setScopes(scopes);
        return resp;
    }

    private CouponScopeResp toScopeResp(CouponTemplateScope s) {
        CouponScopeResp resp = new CouponScopeResp();
        resp.setId(s.getId());
        resp.setScopeType(s.getScopeType().code());
        resp.setTargetId(s.getTargetId());
        resp.setIncludeFlag(s.getIncludeFlag().code());
        return resp;
    }
}
