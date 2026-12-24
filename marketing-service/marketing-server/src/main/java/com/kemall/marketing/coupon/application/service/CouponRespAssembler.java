package com.kemall.marketing.coupon.application.service;

import com.kemall.marketing.coupon.application.dto.AvailableCouponResp;
import com.kemall.marketing.coupon.application.dto.ReceiveCouponResp;
import com.kemall.marketing.coupon.application.dto.UserCouponDetailResp;
import com.kemall.marketing.coupon.application.dto.UserCouponResp;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import org.springframework.stereotype.Component;

/**
 * 优惠券响应装配器：统一 UserCoupon / CouponTemplate 到各类响应对象的映射。
 */
@Component
public class CouponRespAssembler {

    public ReceiveCouponResp toReceiveResp(UserCoupon coupon, CouponTemplate template) {
        ReceiveCouponResp resp = new ReceiveCouponResp();
        resp.setCouponId(coupon.getId());
        resp.setCouponCode(coupon.getCouponCode());
        resp.setStatus(coupon.getStatus().code());
        resp.setReceivedAt(coupon.getReceivedAt());
        resp.setValidStartAt(coupon.getValidStartAt());
        resp.setValidEndAt(coupon.getValidEndAt());
        fillTemplate(resp, template);
        return resp;
    }

    public UserCouponResp toUserCouponResp(UserCoupon coupon, CouponTemplate template) {
        UserCouponResp resp = new UserCouponResp();
        resp.setCouponId(coupon.getId());
        resp.setCouponCode(coupon.getCouponCode());
        resp.setStatus(coupon.getStatus().code());
        resp.setReceivedAt(coupon.getReceivedAt());
        resp.setValidStartAt(coupon.getValidStartAt());
        resp.setValidEndAt(coupon.getValidEndAt());
        if (template != null) {
            resp.setTemplateId(template.getId());
            resp.setTemplateNo(template.getTemplateNo());
            resp.setTemplateName(template.getTemplateName());
            resp.setCouponType(template.getCouponType().code());
            resp.setThresholdAmount(template.getThresholdAmount());
            resp.setDiscountAmount(template.getDiscountAmount());
            resp.setDiscountRate(template.getDiscountRate());
            resp.setMaxDiscountAmount(template.getMaxDiscountAmount());
        }
        return resp;
    }

    public UserCouponDetailResp toUserCouponDetailResp(UserCoupon coupon, CouponTemplate template) {
        UserCouponDetailResp resp = new UserCouponDetailResp();
        resp.setCouponId(coupon.getId());
        resp.setCouponCode(coupon.getCouponCode());
        resp.setStatus(coupon.getStatus().code());
        resp.setReceivedAt(coupon.getReceivedAt());
        resp.setValidStartAt(coupon.getValidStartAt());
        resp.setValidEndAt(coupon.getValidEndAt());
        resp.setLockedOrderNo(coupon.getLockedOrderNo());
        resp.setLockedAt(coupon.getLockedAt());
        resp.setLockExpiredAt(coupon.getLockExpiredAt());
        resp.setUsedOrderNo(coupon.getUsedOrderNo());
        resp.setUsedAt(coupon.getUsedAt());
        resp.setRevokedAt(coupon.getRevokedAt());
        resp.setRevokeReason(coupon.getRevokeReason());
        if (template != null) {
            resp.setTemplateId(template.getId());
            resp.setTemplateNo(template.getTemplateNo());
            resp.setTemplateName(template.getTemplateName());
            resp.setCouponType(template.getCouponType().code());
            resp.setThresholdAmount(template.getThresholdAmount());
            resp.setDiscountAmount(template.getDiscountAmount());
            resp.setDiscountRate(template.getDiscountRate());
            resp.setMaxDiscountAmount(template.getMaxDiscountAmount());
        }
        return resp;
    }

    public AvailableCouponResp toAvailableResp(CouponTemplate template, int receivedCount) {
        AvailableCouponResp resp = new AvailableCouponResp();
        resp.setTemplateId(template.getId());
        resp.setTemplateNo(template.getTemplateNo());
        resp.setTemplateName(template.getTemplateName());
        resp.setCouponType(template.getCouponType().code());
        resp.setThresholdAmount(template.getThresholdAmount());
        resp.setDiscountAmount(template.getDiscountAmount());
        resp.setDiscountRate(template.getDiscountRate());
        resp.setMaxDiscountAmount(template.getMaxDiscountAmount());
        resp.setTotalCount(template.getTotalCount());
        resp.setIssuedCount(template.getIssuedCount());
        resp.setRemainingStock(Math.max(template.getTotalCount() - template.getIssuedCount(), 0));
        resp.setPerUserLimit(template.getPerUserLimit());
        resp.setReceiveStartAt(template.getReceiveStartAt());
        resp.setReceiveEndAt(template.getReceiveEndAt());
        resp.setValidType(template.getValidType() == null ? null : template.getValidType().code());
        resp.setValidStartAt(template.getValidStartAt());
        resp.setValidEndAt(template.getValidEndAt());
        resp.setValidDays(template.getValidDays());
        resp.setStackable(template.isStackable());
        resp.setDescription(template.getDescription());
        resp.setReceivedCount(receivedCount);
        resp.setRemainingQuota(Math.max(template.getPerUserLimit() - receivedCount, 0));
        return resp;
    }

    private void fillTemplate(ReceiveCouponResp resp, CouponTemplate template) {
        if (template == null) {
            return;
        }
        resp.setTemplateId(template.getId());
        resp.setTemplateNo(template.getTemplateNo());
        resp.setTemplateName(template.getTemplateName());
        resp.setCouponType(template.getCouponType().code());
        resp.setThresholdAmount(template.getThresholdAmount());
        resp.setDiscountAmount(template.getDiscountAmount());
        resp.setDiscountRate(template.getDiscountRate());
        resp.setMaxDiscountAmount(template.getMaxDiscountAmount());
    }
}
