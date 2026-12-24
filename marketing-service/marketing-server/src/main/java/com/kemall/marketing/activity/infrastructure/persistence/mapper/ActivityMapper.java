package com.kemall.marketing.activity.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.activity.infrastructure.persistence.entity.ActivityPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 营销活动 Mapper。
 *
 * <p>活动状态变更走条件更新（{@link #updateStatus}），影响行数=0 视为状态冲突（409）。</p>
 */
@Mapper
public interface ActivityMapper extends BaseMapper<ActivityPO> {

    /**
     * 按活动编号查询（uk_activity_no 唯一）。
     */
    @Select("""
            SELECT * FROM marketing_activity
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND activity_no = #{activityNo}
            """)
    ActivityPO findByActivityNo(@Param("tenantId") long tenantId,
                                @Param("shopId") long shopId,
                                @Param("activityNo") String activityNo);

    /**
     * 活动行锁（编辑/发布/状态变更固定入口）。
     */
    @Select("""
            SELECT * FROM marketing_activity
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND activity_no = #{activityNo}
            FOR UPDATE
            """)
    ActivityPO findByActivityNoForUpdate(@Param("tenantId") long tenantId,
                                         @Param("shopId") long shopId,
                                         @Param("activityNo") String activityNo);

    /**
     * 按 ID 行锁。
     */
    @Select("""
            SELECT * FROM marketing_activity
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
            FOR UPDATE
            """)
    ActivityPO findByIdForUpdate(@Param("tenantId") long tenantId,
                                 @Param("shopId") long shopId,
                                 @Param("id") long id);

    /**
     * 发布：更新 rule_version 与状态（由应用层按时间计算 status）。
     */
    @Update("""
            UPDATE marketing_activity
            SET rule_version = #{ruleVersion}, status = #{status}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
            """)
    int publish(@Param("tenantId") long tenantId,
                @Param("shopId") long shopId,
                @Param("id") long id,
                @Param("ruleVersion") int ruleVersion,
                @Param("status") int status);

    /**
     * 状态条件迁移：仅当当前状态在 expectedStatuses 内才更新，影响行数=0 视为并发冲突。
     */
    @Update("""
            UPDATE marketing_activity
            SET status = #{targetStatus}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
              AND status IN (${expectedStatuses})
            """)
    int updateStatus(@Param("tenantId") long tenantId,
                     @Param("shopId") long shopId,
                     @Param("id") long id,
                     @Param("targetStatus") int targetStatus,
                     @Param("expectedStatuses") String expectedStatuses);
}
