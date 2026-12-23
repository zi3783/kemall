package com.kemall.common.security.consumer;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.security.context.LoginUser;

/**
 * 消费者空间上下文加载 SPI（懒加载时被调用）。
 * <p>
 * 契约要求 fail-close：无法确定上下文时返回 {@code null}，不得抛异常中断请求；
 * 异常场景由 {@link LazyConsumerSpace} 兜底降级为无上下文。
 * <p>
 * 实现方必须校验上下文与会话的绑定关系：会话不存在、已撤销或已过期时，
 * 上下文一律视为不可用。
 */
public interface ConsumerSpaceLoader {

    /**
     * 按当前登录用户的会话加载消费者空间上下文。
     *
     * @param user 当前登录用户（取 sessionId / userId）
     * @return 上下文；无上下文或不可用时返回 null
     */
    ConsumerSpaceContext load(LoginUser user);
}
