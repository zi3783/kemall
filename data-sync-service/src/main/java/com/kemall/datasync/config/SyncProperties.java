package com.kemall.datasync.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Canal Kafka 同步配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "kemall.sync")
public class SyncProperties {

    /** Canal 投递的同步事件 Topic */
    private String topic = "product_sync_version";

    /** 消费组 */
    private String consumerGroup = "data-sync-service";

    /** 重试耗尽后的死信 Topic */
    private String deadLetterTopic = "product_sync_version.DLT";
}
