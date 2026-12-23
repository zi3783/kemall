package com.kemall.iam.customer.application.service;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.iam.api.dto.customer.CustomerSpaceContextInfo;
import com.kemall.iam.api.dto.customer.CustomerSpaceSwitchRequest;
import com.kemall.iam.api.enums.CustomerSpaceType;
import com.kemall.iam.auth.application.port.SessionStore;
import com.kemall.iam.auth.domain.exception.SessionInvalidException;
import com.kemall.iam.auth.domain.model.AuthSession;
import com.kemall.iam.customer.application.port.ConsumerSpaceStore;
import com.kemall.iam.customer.domain.exception.CustomerBusinessException;
import com.kemall.iam.customer.domain.exception.CustomerErrorCode;
import com.kemall.iam.customer.domain.exception.CustomerNotFoundException;
import com.kemall.iam.customer.domain.model.Customer;
import com.kemall.iam.customer.domain.repository.CustomerRepository;
import com.kemall.iam.tenancy.domain.exception.ShopNotFoundException;
import com.kemall.iam.tenancy.domain.exception.TenantNotFoundException;
import com.kemall.iam.tenancy.domain.exception.TenancyBusinessException;
import com.kemall.iam.tenancy.domain.exception.TenancyErrorCode;
import com.kemall.iam.tenancy.domain.model.Shop;
import com.kemall.iam.tenancy.domain.model.Tenant;
import com.kemall.iam.tenancy.domain.repository.ShopRepository;
import com.kemall.iam.tenancy.domain.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * 消费者空间上下文应用服务。
 * <p>
 * 独立于租户/店铺/平台管理员工作空间协议：不重签 Token、不写
 * {@link AuthSession} 的租户字段，上下文仅存 Redis（{@code iam:consumer:space:{sessionId}}）。
 * <ul>
 *   <li>准入：消费者身份有效 + 租户正常未过期 + 店铺启用，不要求买家成员关系</li>
 *   <li>失效：读取时校验会话（fail-close），会话过期/被撤销后上下文不可用</li>
 *   <li>并发：复用会话锁 {@code iam:lock:refresh:{sessionId}}，与刷新/工作空间切换串行化</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomerSpaceAppService {

    /** 与 Refresh / 工作空间切换共用同一把会话锁，避免并发上下文冲突 */
    private static final String SESSION_LOCK_PREFIX = "iam:lock:refresh:";

    private final CustomerRepository customerRepository;
    private final ShopRepository shopRepository;
    private final TenantRepository tenantRepository;
    private final SessionStore sessionStore;
    private final ConsumerSpaceStore consumerSpaceStore;
    private final RedissonClient redissonClient;

    @Value("${kemall.security.jwt.refresh-expiration}")
    private long refreshExpirationSec;

    /**
     * 切换消费者空间：校验准入 → 覆盖写 Redis 上下文 → 返回上下文信息。
     */
    public CustomerSpaceContextInfo switchSpace(Long userId, String sessionId, CustomerSpaceSwitchRequest request) {
        RLock lock = redissonClient.getLock(SESSION_LOCK_PREFIX + sessionId);
        boolean locked;
        try {
            locked = lock.tryLock(500L, 15_000L, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CustomerBusinessException(CustomerErrorCode.CUSTOMER_SPACE_SWITCH_BUSY);
        }
        if (!locked) {
            throw new CustomerBusinessException(CustomerErrorCode.CUSTOMER_SPACE_SWITCH_BUSY);
        }

        try {
            requireSession(userId, sessionId);
            Customer customer = requireActiveCustomer(userId);

            Shop shop = shopRepository.findById(request.getShopId())
                    .orElseThrow(() -> new ShopNotFoundException(request.getShopId()));
            if (!shop.belongsTo(request.getTenantId())) {
                throw new TenancyBusinessException(TenancyErrorCode.SHOP_NOT_IN_TENANT);
            }
            if (!shop.isActive()) {
                throw new TenancyBusinessException(TenancyErrorCode.SHOP_UNAVAILABLE);
            }

            Tenant tenant = tenantRepository.findById(shop.getTenantId())
                    .orElseThrow(() -> new TenantNotFoundException(shop.getTenantId()));
            if (!tenant.isUsable(LocalDateTime.now())) {
                throw new TenancyBusinessException(TenancyErrorCode.TENANT_UNAVAILABLE);
            }

            LocalDateTime now = LocalDateTime.now();
            ConsumerSpaceContext context = ConsumerSpaceContext.builder()
                    .sessionId(sessionId)
                    .userId(userId)
                    .customerId(customer.getId())
                    .tenantId(shop.getTenantId())
                    .shopId(shop.getId())
                    .tenantName(tenant.getTenantName())
                    .shopName(shop.getShopName())
                    .switchedAt(now)
                    .build();
            consumerSpaceStore.save(context, Duration.ofSeconds(refreshExpirationSec));

            log.info("[CUSTOMER-SPACE] 切换成功 userId={} sessionId={} tenantId={} shopId={}",
                    userId, sessionId, context.getTenantId(), context.getShopId());

            return toInfo(context);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 当前消费者空间。上下文不存在或会话已失效时返回 NONE；
     * 会话失效时顺带清理孤儿上下文 key。
     */
    public CustomerSpaceContextInfo getCurrent(Long userId, String sessionId) {
        ConsumerSpaceContext context = consumerSpaceStore.get(sessionId);
        if (context == null) {
            return CustomerSpaceContextInfo.none();
        }
        if (!isSessionUsable(userId, sessionId)) {
            log.info("[CUSTOMER-SPACE] 会话已失效，清理孤儿上下文 sessionId={}", sessionId);
            consumerSpaceStore.delete(sessionId);
            return CustomerSpaceContextInfo.none();
        }
        return toInfo(context);
    }

    /**
     * 离开当前消费者空间（幂等）。
     */
    public void leave(String sessionId) {
        consumerSpaceStore.delete(sessionId);
        log.info("[CUSTOMER-SPACE] 离开空间 sessionId={}", sessionId);
    }

    // ==================== Utils ====================

    private boolean isSessionUsable(Long userId, String sessionId) {
        AuthSession session = sessionStore.getSession(sessionId);
        return session != null
                && !session.isRevoked()
                && session.getExpiresAt() != null
                && session.getExpiresAt().isAfter(LocalDateTime.now())
                && session.getUserId() != null
                && session.getUserId().equals(userId);
    }

    private AuthSession requireSession(Long userId, String sessionId) {
        if (!isSessionUsable(userId, sessionId)) {
            throw new SessionInvalidException();
        }
        return sessionStore.getSession(sessionId);
    }

    private Customer requireActiveCustomer(Long userId) {
        Customer customer = customerRepository.findByUserId(userId)
                .orElseThrow(() -> new CustomerNotFoundException(userId));
        if (!customer.isActive()) {
            throw new CustomerBusinessException(CustomerErrorCode.CUSTOMER_UNAVAILABLE);
        }
        return customer;
    }

    private CustomerSpaceContextInfo toInfo(ConsumerSpaceContext context) {
        return CustomerSpaceContextInfo.builder()
                .spaceType(CustomerSpaceType.SHOP)
                .customerId(context.getCustomerId())
                .userId(context.getUserId())
                .tenantId(context.getTenantId())
                .tenantName(context.getTenantName())
                .shopId(context.getShopId())
                .shopName(context.getShopName())
                .switchedAt(context.getSwitchedAt())
                .build();
    }
}
