package com.kemall.marketing.coupon.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import com.kemall.marketing.common.util.Hashing;
import com.kemall.marketing.coupon.application.command.RevokeCouponCommand;
import com.kemall.marketing.coupon.application.dto.UserCouponDetailResp;
import com.kemall.marketing.coupon.domain.model.CouponOperation;
import com.kemall.marketing.coupon.domain.model.CouponOperationType;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.CouponUseLog;
import com.kemall.marketing.coupon.domain.model.CouponLogActionType;
import com.kemall.marketing.coupon.domain.model.OperatorType;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.model.UserCouponStatus;
import com.kemall.marketing.coupon.domain.repository.CouponOperationRepository;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateRepository;
import com.kemall.marketing.coupon.domain.repository.CouponUseLogRepository;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
import com.kemall.marketing.outbox.application.service.MarketingOutboxWriter;
import com.kemall.marketing.outbox.domain.model.MarketingEventTypes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 撤销用户优惠券应用服务（店铺/租户端）。
 *
 * <p>仅 UNUSED / LOCKED 可撤销；撤销时清空锁定字段以满足 DDL 约束。
 * 幂等基于 coupon_operation（operation_type=REVOKE + Idempotency-Key）唯一键。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponRevokeAppService {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    private final UserCouponRepository userCouponRepository;
    private final CouponTemplateRepository templateRepository;
    private final CouponOperationRepository operationRepository;
    private final CouponUseLogRepository useLogRepository;
    private final CouponRespAssembler assembler;
    private final MarketingOutboxWriter outboxWriter;

    /**
     * 撤销指定用户优惠券。
     */
    @Transactional(rollbackFor = Exception.class)
    public UserCouponDetailResp revoke(String couponCode, String idempotencyKey, RevokeCouponCommand cmd) {
        String key = requireIdempotencyKey(idempotencyKey);
        LoginUser user = UserContext.required();
        long tenantId = requireTenantId(user);
        long shopId = user.getShopId() == null ? 0L : user.getShopId();
        Long shopScope = shopId > 0 ? shopId : null;
        Long operatorId = user.getUserId();

        // 幂等预检：同键已成功则直接返回已有结果
        Optional<CouponOperation> existing = operationRepository.findByIdempotencyKey(
                tenantId, CouponOperationType.REVOKE, key);
        if (existing.isPresent()) {
            return replayRevoke(existing.get(), tenantId, couponCode);
        }

        UserCoupon coupon = userCouponRepository.findByCouponCodeForUpdate(tenantId, shopScope, couponCode)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.USER_COUPON_NOT_FOUND,
                        Map.of("couponCode", couponCode)));

        if (!coupon.isRevocable()) {
            throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_STATUS_INVALID,
                    Map.of("couponCode", couponCode, "currentStatus", coupon.getStatus().name()));
        }

        LocalDateTime now = LocalDateTime.now();
        UserCouponStatus beforeStatus = coupon.getStatus();
        int affected = userCouponRepository.revoke(tenantId, coupon.getId(), now, cmd.getRevokeReason());
        if (affected == 0) {
            throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_STATUS_INVALID,
                    Map.of("couponCode", couponCode, "currentStatus", beforeStatus.name()));
        }

        long operationId = IdWorker.getId();
        String requestHash = Hashing.sha256Hex(couponCode + ":" + cmd.getRevokeReason());
        operationRepository.save(CouponOperation.succeeded(operationId, tenantId, coupon.getId(),
                CouponOperationType.REVOKE, key, requestHash, OperatorType.SHOP, operatorId, now));

        useLogRepository.save(CouponUseLog.builder()
                .tenantId(tenantId)
                .couponId(coupon.getId())
                .operationId(operationId)
                .actionType(CouponLogActionType.REVOKE)
                .beforeStatus(beforeStatus)
                .afterStatus(UserCouponStatus.REVOKED)
                .operatorType(OperatorType.SHOP)
                .operatorId(operatorId)
                .remark(cmd.getRevokeReason())
                .build());

        writeRevokedEvent(coupon, tenantId, cmd.getRevokeReason());

        coupon.setStatus(UserCouponStatus.REVOKED);
        coupon.setRevokedAt(now);
        coupon.setRevokeReason(cmd.getRevokeReason());
        CouponTemplate template = templateRepository.findById(tenantId, coupon.getTemplateId()).orElse(null);
        return assembler.toUserCouponDetailResp(coupon, template);
    }

    private UserCouponDetailResp replayRevoke(CouponOperation operation, long tenantId, String couponCode) {
        if (!operation.getStatus().isSuccess()) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_OPERATION_IN_PROGRESS,
                    Map.of("idempotencyKey", operation.getIdempotencyKey()));
        }
        UserCoupon coupon = userCouponRepository.findByCouponCodeForUpdate(tenantId, null, couponCode)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.USER_COUPON_NOT_FOUND,
                        Map.of("couponCode", couponCode)));
        if (!coupon.getId().equals(operation.getCouponId())) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_OPERATION_IDEMPOTENCY_CONFLICT,
                    Map.of("idempotencyKey", operation.getIdempotencyKey(),
                            "existCouponId", operation.getCouponId(),
                            "requestCouponId", coupon.getId()));
        }
        CouponTemplate template = templateRepository.findById(tenantId, coupon.getTemplateId()).orElse(null);
        return assembler.toUserCouponDetailResp(coupon, template);
    }

    private void writeRevokedEvent(UserCoupon coupon, long tenantId, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("couponId", coupon.getId());
        payload.put("couponCode", coupon.getCouponCode());
        payload.put("templateId", coupon.getTemplateId());
        payload.put("userId", coupon.getUserId());
        payload.put("shopId", coupon.getShopId());
        payload.put("revokeReason", reason);
        outboxWriter.write(MarketingEventTypes.COUPON_REVOKED,
                MarketingEventTypes.COUPON_REVOKED + ":" + coupon.getCouponCode(),
                tenantId, coupon.getShopId(), MarketingEventTypes.AGGREGATE_USER_COUPON,
                coupon.getId(), payload);
    }

    private String requireIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new MarketingBusinessException(MarketingErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        }
        if (idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new MarketingBusinessException(MarketingErrorCode.IDEMPOTENCY_KEY_INVALID,
                    Map.of("length", idempotencyKey.length()));
        }
        return idempotencyKey;
    }

    private static long requireTenantId(LoginUser user) {
        if (user.getTenantId() == null || user.getTenantId() <= 0) {
            throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_NOT_FOUND,
                    Map.of("reason", "租户上下文缺失"));
        }
        return user.getTenantId();
    }
}
