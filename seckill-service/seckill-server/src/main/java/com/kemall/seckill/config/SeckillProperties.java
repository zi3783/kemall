package com.kemall.seckill.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 秒杀服务业务参数。
 *
 * <p>所有默认值都按「单桶上限 1000、限购槽 256、Stream 保留 1 万条」给出；
 * 调整 {@code lock.slots} 会让存量用户的限购槽路由漂移，只能在新活动上线时变更。</p>
 */
@Data
@ConfigurationProperties(prefix = "seckill")
public class SeckillProperties {

    /** 限购分片槽数（固定值，crc32(userId) % slots） */
    private int lockSlots = 256;

    /** 库存桶参数 */
    private final Bucket bucket = new Bucket();

    /** 请求状态参数 */
    private final Request request = new Request();

    /** Stream 参数 */
    private final Stream stream = new Stream();

    /** 预热写入的 Key 在活动结束后保留天数（核账窗口） */
    private int retentionDays = 7;

    @Data
    public static class Bucket {

        /** 单桶上限：预热时按 ceil(quotaTotal / maxPerBucket) 计算桶数 */
        private int maxPerBucket = 1000;

        /** 单商品桶数上限：配额极大时避免 Key 数量爆炸 */
        private int maxCount = 64;

        /** 同一库存桶的最大尝试次数（结果未知时用同一 deductId 重试，不得切换桶） */
        private int maxAttempts = 3;
    }

    @Data
    public static class Request {

        /** 请求状态与明细 Key 的 TTL（秒） */
        private long statusTtlSeconds = 86400L;
    }

    @Data
    public static class Stream {

        /** Stream 近似长度上限（XADD MAXLEN ~） */
        private int maxLen = 10000;
    }
}
