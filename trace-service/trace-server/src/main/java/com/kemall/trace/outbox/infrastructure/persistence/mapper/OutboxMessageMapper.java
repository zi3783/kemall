package com.kemall.trace.outbox.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trace.outbox.infrastructure.persistence.entity.OutboxMessagePO;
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
     */
    @Select("""
            SELECT * FROM outbox_message
            WHERE status IN (0, 3)
              AND next_retry_at IS NOT NULL
              AND next_retry_at &lt;= NOW(3)
              AND id &gt; #{lastId}
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<OutboxMessagePO> scanDue(@Param("lastId") long lastId, @Param("limit") int limit);

    /**
     * 抢占投递：0/3 → 1 投递中（原子条件更新，防多实例/多轮重复投递）。
     */
    @Update("""
            UPDATE outbox_message
            SET status = 1, locked_until = #{lockedUntil}
            WHERE id = #{id} AND status IN (0, 3)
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
