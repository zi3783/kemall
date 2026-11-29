package com.kemall.common.contract.constant;

/**
 * IAM 会话 Redis Key 契约：IAM 与网关共用，防止 key 漂移。
 */
public final class IamSessionKeys {

    public static final String SESSION_PREFIX = "iam:session:";
    public static final String USER_SESSIONS_PREFIX = "iam:user:sessions:";

    public static String sessionKey(String sessionId) {
        return SESSION_PREFIX + sessionId;
    }

    public static String userSessionsKey(Long userId) {
        return USER_SESSIONS_PREFIX + userId;
    }

    private IamSessionKeys() {
    }
}
