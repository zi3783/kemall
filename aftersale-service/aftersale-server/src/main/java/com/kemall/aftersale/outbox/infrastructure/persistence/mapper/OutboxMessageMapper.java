package com.kemall.aftersale.outbox.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.outbox.infrastructure.persistence.entity.OutboxMessagePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Outbox Mapper。
 *
 * <p>投递抢占用 {@code locked_until} 作为租约：发送中的消息在租约过期后
 * 允许其他轮次（或崩溃后重启的实例）原子接管，无需额外锁列。</p>
 */
@Mapper
public interface OutboxMessageMapper extends BaseMapper<OutboxMessagePO> {

    /**
     * 游标扫描到期消息：待发送/待重试按 next_retry_at 到期，发送中按租约到期。
     */
    @Select("""
            <script>
            SELECT * FROM outbox_message
            WHERE id &gt; #{lastId}
              AND (
                    (status IN (0, 3) AND (next_retry_at IS NULL OR next_retry_at &lt;= NOW(3)))
                 OR (status = 1 AND (locked_until IS NULL OR locked_until &lt;= NOW(3)))
              )
            ORDER BY id ASC
            LIMIT #{limit}
            </script>
            """)
    List<OutboxMessagePO> scanDue(@Param("lastId") long lastId, @Param("limit") int limit);

    /**
     * 抢占投递（原子条件更新）：待发送/待重试到期，或发送中且租约已过期。
     */
    @Update("""
            <script>
            UPDATE outbox_message
            SET status = 1, locked_until = #{leaseUntil}
            WHERE id = #{id}
              AND (
                    (status IN (0, 3) AND (next_retry_at IS NULL OR next_retry_at &lt;= NOW(3)))
                 OR (status = 1 AND (locked_until IS NULL OR locked_until &lt;= NOW(3)))
              )
            </script>
            """)
    int markDispatching(@Param("id") long id, @Param("leaseUntil") LocalDateTime leaseUntil);

    @Update("""
            UPDATE outbox_message
            SET status = 2, published_at = #{publishedAt}, last_error = NULL,
                next_retry_at = NULL, locked_until = NULL
            WHERE id = #{id}
            """)
    int markDispatched(@Param("id") long id, @Param("publishedAt") LocalDateTime publishedAt);

    @Update("""
            UPDATE outbox_message
            SET status = #{status}, retry_count = #{retryCount}, next_retry_at = #{nextRetryAt},
                last_error = #{lastError}, locked_until = NULL
            WHERE id = #{id}
            """)
    int markRetryOrDead(@Param("id") long id, @Param("status") int status,
                        @Param("retryCount") int retryCount,
                        @Param("nextRetryAt") LocalDateTime nextRetryAt,
                        @Param("lastError") String lastError);
}
