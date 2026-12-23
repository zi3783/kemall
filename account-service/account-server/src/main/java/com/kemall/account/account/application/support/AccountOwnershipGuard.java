package com.kemall.account.account.application.support;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.account.domain.model.Account;
import com.kemall.account.account.domain.model.AccountOwnerType;

import java.util.Map;

/**
 * 账户归属校验守卫（信任边界统一收口）。
 *
 * <p>信任模型：</p>
 * <ul>
 *   <li>可信：令牌内的 userId / memberId / 工作空间（店铺、租户、平台，由 iam 切换工作空间
 *       保证归属），业务接口一律从令牌取作用域，不接受前端传参；</li>
 *   <li>不可信：消费者接口的 {@code tenantId}（消费者令牌为平台级身份，无租户上下文，
 *       只能由调用方传入）。</li>
 * </ul>
 *
 * <p>归属判定以账户本体为准：定位到账户后强校验归属，不符一律按「账户不存在」（53011）
 * 处理以防枚举——伪造 tenantId 只能得到 404/空结果，无法触达他人数据。
 * 查询与资金命令必须先经本守卫，再进入幂等门闩与资金管线。</p>
 */
public final class AccountOwnershipGuard {

    private AccountOwnershipGuard() {
    }

    /**
     * 消费者归属校验：账户必须为用户账户且归属当前登录用户。
     *
     * @param account 已定位的账户（可为 null：未定位到同样按不存在处理）
     * @param userId  令牌中的当前用户 ID
     */
    public static void requireConsumerOwned(Account account, long userId) {
        boolean owned = account != null
                && account.getOwnerType() == AccountOwnerType.USER
                && account.getOwnerId() == userId;
        if (!owned) {
            throw notFound(account);
        }
    }

    /**
     * 店铺作用域校验：账户必须属于当前店铺工作空间（tenantId + shopId 来自令牌，可信）。
     */
    public static void requireShopScoped(Account account, long tenantId, long shopId) {
        boolean scoped = account != null
                && account.getTenantId() == tenantId
                && account.getShopId() == shopId;
        if (!scoped) {
            throw notFound(account);
        }
    }

    /**
     * 平台/租户视角定位校验：账户存在且租户匹配（平台跨租户时 tenantId 为显式传参）。
     */
    public static void requireTenantScoped(Account account, long tenantId) {
        boolean scoped = account != null && account.getTenantId() == tenantId;
        if (!scoped) {
            throw notFound(account);
        }
    }

    private static AccountBusinessException notFound(Account account) {
        return new AccountBusinessException(AccountErrorCode.ACCOUNT_NOT_FOUND,
                Map.of("accountId", account == null ? "" : String.valueOf(account.getId())));
    }
}
