package com.kemall.account.outbox.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.outbox.infrastructure.persistence.entity.OutboxMessagePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Outbox Mapper。
 *
 * <p>投递扫描按 {@code status + next_retry_at} 游标推进；本表无租约列，多实例互斥由
 * Redisson 分布式锁保证（定时任务 + 立即投递共享同一把锁），发送为 at-least-once，
 * 下游按 event_id / aggregate_version 去重与排序。</p>
 */
@Mapper
public interface OutboxMessageMapper extends BaseMapper<OutboxMessagePO> {

    /**
     * 游标扫描待投递且已到重试时间的消息。
     */
    @Select("""
            SELECT * FROM outbox_message
            WHERE id > #{lastId} AND status = 0
              AND (next_retry_at IS NULL OR next_retry_at <= NOW(3))
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<OutboxMessagePO> scanDue(@Param("lastId") long lastId, @Param("limit") int limit);

    /**
     * 标记已投递（仅待投递状态生效，防止覆盖人工处置结论）。
     */
    @Update("""
            UPDATE outbox_message
            SET status = 1, published_at = #{publishedAt}, last_error = NULL, next_retry_at = NULL
            WHERE id = #{id} AND status = 0
            """)
    int markPublished(@Param("id") long id, @Param("publishedAt") LocalDateTime publishedAt);

    /**
     * 记录一次投递失败并安排下次重试（仍为待投递）。
     */
    @Update("""
            UPDATE outbox_message
            SET retry_count = #{retryCount}, next_retry_at = #{nextRetryAt}, last_error = #{lastError}
            WHERE id = #{id} AND status = 0
            """)
    int markRetry(@Param("id") long id,
                  @Param("retryCount") int retryCount,
                  @Param("nextRetryAt") LocalDateTime nextRetryAt,
                  @Param("lastError") String lastError);

    /**
     * 超过最大重试次数置为投递失败（保留错误与次数，等待人工排查/重投）。
     */
    @Update("""
            UPDATE outbox_message
            SET status = 2, retry_count = #{retryCount}, next_retry_at = NULL,
                last_error = #{lastError}
            WHERE id = #{id} AND status = 0
            """)
    int markFailed(@Param("id") long id,
                   @Param("retryCount") int retryCount,
                   @Param("lastError") String lastError);

    /**
     * 投递失败消息数量（告警阈值）。
     */
    @Select("SELECT COUNT(*) FROM outbox_message WHERE status = 2")
    long countFailed();

    /**
     * 投递失败消息分页（人工排查）。
     */
    @Select("""
            SELECT * FROM outbox_message
            WHERE status = 2
            ORDER BY id DESC
            LIMIT #{offset}, #{limit}
            """)
    List<OutboxMessagePO> pageFailed(@Param("offset") int offset, @Param("limit") int limit);

    /**
     * 人工重投：失败 → 待投递（清零重试次数并立即到期）。
     */
    @Update("""
            UPDATE outbox_message
            SET status = 0, retry_count = 0, next_retry_at = #{now}, last_error = NULL
            WHERE id = #{id} AND status = 2
            """)
    int retryFailed(@Param("id") long id, @Param("now") LocalDateTime now);
}
