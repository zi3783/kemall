package com.kemall.marketing.coupon.application.service;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.security.context.UserContext;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import com.kemall.marketing.coupon.application.command.ReceiveCouponCommand;
import com.kemall.marketing.coupon.application.dto.ReceiveCouponResp;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateRepository;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * 领取优惠券应用服务：幂等预检 + 分布式锁 + 委派事务服务。
 *
 * <p>锁粒度为 (tenantId, templateId, userId)：限领校验是「计数 + 插入」，
 * 无单行可锁；锁模板行会把全量用户串行化，故采用细粒度 Redisson 锁。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponReceiveAppService {

    private static final String LOCK_KEY_PREFIX = "marketing:coupon:receive:";

    private static final long LOCK_WAIT_SECONDS = 3L;

    private static final long LOCK_LEASE_SECONDS = 10L;

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    private final CouponTemplateRepository templateRepository;
    private final UserCouponRepository userCouponRepository;
    private final CouponReceiveTxService receiveTxService;
    private final CouponRespAssembler assembler;
    private final RedissonClient redissonClient;

    /**
     * 领取优惠券（一次一张）。
     */
    public ReceiveCouponResp receive(String idempotencyKey, ReceiveCouponCommand cmd) {
        String key = requireIdempotencyKey(idempotencyKey);
        ConsumerSpaceContext space = UserContext.requiredConsumerSpace();
        long tenantId = space.getTenantId();
        long shopId = space.getShopId() == null ? 0L : space.getShopId();
        long userId = UserContext.required().getUserId();
        String templateNo = cmd.getTemplateNo();

        CouponTemplate template = templateRepository.findByTemplateNo(tenantId, shopId, templateNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND,
                        Map.of("templateNo", templateNo)));

        // 幂等预检：同键同模板同用户直接返回已有券，否则视为参数冲突
        Optional<UserCoupon> existing = userCouponRepository.findByReceiveRequestId(tenantId, key);
        if (existing.isPresent()) {
            return handleExistingRequest(existing.get(), template, userId);
        }

        RLock lock = redissonClient.getLock(LOCK_KEY_PREFIX + tenantId + ":" + template.getId() + ":" + userId);
        boolean locked;
        try {
            locked = lock.tryLock(LOCK_WAIT_SECONDS, LOCK_LEASE_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_RECEIVE_REQUEST_DUPLICATE,
                    Map.of("reason", "获取领取锁被中断", "templateNo", templateNo));
        }
        if (!locked) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_RECEIVE_REQUEST_DUPLICATE,
                    Map.of("templateNo", templateNo, "userId", userId));
        }

        try {
            UserCoupon coupon = receiveTxService.receive(tenantId, shopId, userId, templateNo, key);
            return assembler.toReceiveResp(coupon, template);
        } catch (DuplicateKeyException e) {
            // 并发下同一幂等键或编码冲突：回查确认是否为同一请求
            Optional<UserCoupon> concurrent = userCouponRepository.findByReceiveRequestId(tenantId, key);
            if (concurrent.isPresent()) {
                return handleExistingRequest(concurrent.get(), template, userId);
            }
            throw e;
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private ReceiveCouponResp handleExistingRequest(UserCoupon existing, CouponTemplate template, long userId) {
        if (existing.getTemplateId().equals(template.getId()) && existing.getUserId().equals(userId)) {
            return assembler.toReceiveResp(existing, template);
        }
        throw new MarketingBusinessException(MarketingErrorCode.COUPON_RECEIVE_REQUEST_CONFLICT,
                Map.of("idempotencyKey", existing.getReceiveRequestId(),
                        "existTemplateId", existing.getTemplateId(),
                        "requestTemplateId", template.getId()));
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
}
