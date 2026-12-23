package com.kemall.common.security.consumer;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.security.context.LoginUser;

/**
 * 空实现：classpath 无 Redis 且无其他实现时兜底，保证注入不失败。
 * <p>
 * 恒返回 null，即所有消费者空间读取都表现为"无上下文"。
 */
public class NoopConsumerSpaceLoader implements ConsumerSpaceLoader {

    @Override
    public ConsumerSpaceContext load(LoginUser user) {
        return null;
    }
}
