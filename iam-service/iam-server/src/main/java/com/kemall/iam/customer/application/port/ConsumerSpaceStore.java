package com.kemall.iam.customer.application.port;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;

import java.time.Duration;

/**
 * 消费者空间上下文存储端口。
 * <p>
 * key 契约：{@code iam:consumer:space:{sessionId}}（IamSessionKeys），
 * 上下文与会话一一关联，失效语义由读取方校验会话保证（fail-close）。
 */
public interface ConsumerSpaceStore {

    /**
     * 覆盖写上下文并设置 TTL。
     */
    void save(ConsumerSpaceContext context, Duration ttl);

    /**
     * 读取上下文；不存在或反序列化失败返回 null。
     */
    ConsumerSpaceContext get(String sessionId);

    /**
     * 删除上下文，幂等。
     */
    void delete(String sessionId);
}
