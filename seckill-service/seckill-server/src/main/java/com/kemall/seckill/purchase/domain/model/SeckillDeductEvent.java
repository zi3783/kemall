package com.kemall.seckill.purchase.domain.model;

/**
 * 扣减成功事件（领域事件，只表达业务事实）。
 *
 * <p>序列化为 Redis Stream / Kafka 消息的字段映射由仓储适配器负责，
 * 领域层不感知存储载体。</p>
 */
public record SeckillDeductEvent(long tenantId,
                                 long shopId,
                                 long userId,
                                 long activityId,
                                 long seckillSkuId,
                                 long skuId,
                                 int quantity,
                                 String requestNo,
                                 int bucketId) {
}
