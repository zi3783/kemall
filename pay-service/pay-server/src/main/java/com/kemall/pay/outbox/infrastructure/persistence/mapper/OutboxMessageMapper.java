package com.kemall.pay.outbox.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.pay.outbox.infrastructure.persistence.entity.OutboxMessagePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Outbox Mapper。
 */
@Mapper
public interface OutboxMessageMapper extends BaseMapper<OutboxMessagePO> {

    /**
     * 游标扫描到期消息。
     *
     * <p>status 1（发送中）也会被扫到：next_retry_at 兼作抢占租约到期时间，
     * 投递中被实例崩溃遗留的消息可在租约到期后被后续轮次接管（无需额外锁列）。</p>
     */
    @Select("""
            SELECT * FROM outbox_message
            WHERE status IN (0, 1, 3)
              AND next_retry_at IS NOT NULL
              AND next_retry_at &lt;= NOW(3)
              AND id &gt; #{lastId}
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<OutboxMessagePO> scanDue(@Param("lastId") long lastId, @Param("limit") int limit);

    /**
     * 抢占投递（原子条件更新）：待发送/待重试，或租约已过期的发送中。
     */
    @Update("""
            UPDATE outbox_message
            SET status = 1, next_retry_at = #{leaseUntil}
            WHERE id = #{id}
              AND (status IN (0, 3) OR (status = 1 AND next_retry_at &lt;= NOW(3)))
            """)
    int markDispatching(@Param("id") long id, @Param("leaseUntil") LocalDateTime leaseUntil);

    @Update("""
            UPDATE outbox_message
            SET status = 2, published_at = #{publishedAt}, last_error = NULL, next_retry_at = NULL
            WHERE id = #{id}
            """)
    int markDispatched(@Param("id") long id, @Param("publishedAt") LocalDateTime publishedAt);

    @Update("""
            UPDATE outbox_message
            SET status = #{status}, retry_count = #{retryCount}, next_retry_at = #{nextRetryAt},
                last_error = #{lastError}
            WHERE id = #{id}
            """)
    int markRetryOrDead(@Param("id") long id, @Param("status") int status,
                        @Param("retryCount") int retryCount,
                        @Param("nextRetryAt") LocalDateTime nextRetryAt,
                        @Param("lastError") String lastError);
}
