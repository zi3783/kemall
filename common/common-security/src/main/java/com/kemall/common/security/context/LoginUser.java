package com.kemall.common.security.context;

import lombok.Builder;
import lombok.Data;

import java.io.Serializable;

/**
 * 已认证登录用户上下文（来源：JWT claims）。
 */
@Data
@Builder
public class LoginUser implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;

    private String sessionId;

    private Long tenantId;

    private Long shopId;

    private Long memberId;

    private Long platformMemberId;

    /** 登录客户端类型（签发方写入，可选） */
    private String clientType;

    public boolean inTenantWorkspace() {
        return tenantId != null && shopId == null && memberId != null;
    }

    public boolean inShopWorkspace() {
        return tenantId != null && shopId != null && memberId != null;
    }

    public boolean inPlatformWorkspace() {
        return platformMemberId != null;
    }
}
