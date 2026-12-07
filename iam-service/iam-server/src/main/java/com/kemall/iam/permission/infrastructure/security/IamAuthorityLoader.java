package com.kemall.iam.permission.infrastructure.security;

import com.kemall.common.security.authority.AuthorityLoader;
import com.kemall.common.security.context.LoginUser;
import com.kemall.iam.permission.application.service.PermissionAppService;
import com.kemall.iam.permission.application.support.PermissionScopeFactory;
import com.kemall.iam.permission.domain.model.PermissionScope;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * IAM 权限加载器：覆盖公共默认实现（{@code @Primary}），Redis miss 时回源 DB 并回填。
 * <p>
 * 供公共过滤器的懒加载权限集合在 {@code @PreAuthorize} 触发时调用。
 */
@Component
@Primary
@RequiredArgsConstructor
public class IamAuthorityLoader implements AuthorityLoader {

    private final PermissionAppService permissionAppService;

    @Override
    public Set<String> loadAuthorities(LoginUser user) {
        if (user == null || user.getSessionId() == null || user.getSessionId().isBlank()) {
            return Set.of();
        }
        PermissionScope scope = PermissionScopeFactory.resolve(
                user.getTenantId(), user.getShopId(), user.getMemberId(), user.getPlatformMemberId());
        return permissionAppService.loadAuthorities(user.getSessionId(), scope);
    }
}
