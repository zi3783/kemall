package com.kemall.trade.outbox.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trade.outbox.infrastructure.persistence.entity.OutboxMessagePO;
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
     * 游标扫描到期消息（复用 idx_outbox_dispatch 索引）。
     *
     * <p>status=1（投递中）也会被扫到：locked_until 兼作抢占租约到期时间，
     * 实例崩溃遗留的「投递中」消息可在租约到期后被后续轮次接管（与 pay 侧一致）。</p>
     */
    @Select("""
            SELECT * FROM outbox_message
            WHERE (status IN (0, 3) OR (status = 1 AND locked_until IS NOT NULL AND locked_until &lt;= NOW(3)))
              AND next_retry_at IS NOT NULL
              AND next_retry_at &lt;= NOW(3)
              AND id &gt; #{lastId}
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<OutboxMessagePO> scanDue(@Param("lastId") long lastId, @Param("limit") int limit);

    /**
     * 抢占投递：0/3 → 1 投递中，或租约已过期的 1 被接管（原子条件更新，防多实例/多轮重复投递）。
     */
    @Update("""
            UPDATE outbox_message
            SET status = 1, locked_until = #{lockedUntil}
            WHERE id = #{id}
              AND (status IN (0, 3) OR (status = 1 AND locked_until &lt;= NOW(3)))
            """)
    int markDispatching(@Param("id") long id, @Param("lockedUntil") LocalDateTime lockedUntil);

    @Update("""
            UPDATE outbox_message
            SET status = 2, published_at = #{publishedAt}, locked_until = NULL, last_error = NULL
            WHERE id = #{id}
            """)
    int markDispatched(@Param("id") long id, @Param("publishedAt") LocalDateTime publishedAt);

    @Update("""
            UPDATE outbox_message
            SET status = #{status}, retry_count = #{retryCount}, next_retry_at = #{nextRetryAt},
                locked_until = NULL, last_error = #{lastError}
            WHERE id = #{id}
            """)
    int markRetryOrDead(@Param("id") long id, @Param("status") int status,
                        @Param("retryCount") int retryCount,
                        @Param("nextRetryAt") LocalDateTime nextRetryAt,
                        @Param("lastError") String lastError);
}
