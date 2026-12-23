package com.kemall.common.contract.constant;

/**
 * IAM 会话 Redis Key 契约：IAM 与网关共用，防止 key 漂移。
 */
public final class IamSessionKeys {

    public static final String SESSION_PREFIX = "iam:session:";
    public static final String USER_SESSIONS_PREFIX = "iam:user:sessions:";

    /**
     * 消费者空间上下文 key 前缀，value 为 ConsumerSpaceContext 的 JSON。
     * <p>
     * 与会话一一关联：会话过期/被撤销后上下文即不可用（读取方必须先校验
     * 会话存在且未撤销，fail-close）；孤儿 key 靠 TTL 自然过期。
     */
    public static final String CONSUMER_SPACE_PREFIX = "iam:consumer:space:";

    public static String sessionKey(String sessionId) {
        return SESSION_PREFIX + sessionId;
    }

    public static String userSessionsKey(Long userId) {
        return USER_SESSIONS_PREFIX + userId;
    }

    public static String consumerSpaceKey(String sessionId) {
        return CONSUMER_SPACE_PREFIX + sessionId;
    }

    private IamSessionKeys() {
    }
}
