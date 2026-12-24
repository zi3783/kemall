package com.kemall.marketing.activity.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.activity.infrastructure.persistence.entity.ActivityVersionPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 活动版本 Mapper。
 *
 * <p>发布时旧 PUBLISHED 版本置 RETIRED，当前 DRAFT 版本置 PUBLISHED，
 * 两步都在同一事务内完成。</p>
 */
@Mapper
public interface ActivityVersionMapper extends BaseMapper<ActivityVersionPO> {

    /**
     * 按活动 + 版本号查询。
     */
    @Select("""
            SELECT * FROM activity_version
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId} AND rule_version = #{ruleVersion}
            """)
    ActivityVersionPO findByActivityAndVersion(@Param("tenantId") long tenantId,
                                               @Param("activityId") long activityId,
                                               @Param("ruleVersion") int ruleVersion);

    /**
     * 按活动 + 版本号行锁（发布/编辑规则固定入口）。
     */
    @Select("""
            SELECT * FROM activity_version
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId} AND rule_version = #{ruleVersion}
            FOR UPDATE
            """)
    ActivityVersionPO findByActivityAndVersionForUpdate(@Param("tenantId") long tenantId,
                                                         @Param("activityId") long activityId,
                                                         @Param("ruleVersion") int ruleVersion);

    /**
     * 活动当前 DRAFT 版本（同一活动只允许一个）。
     */
    @Select("""
            SELECT * FROM activity_version
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId} AND status = 0
            LIMIT 1
            """)
    ActivityVersionPO findDraftVersion(@Param("tenantId") long tenantId,
                                       @Param("activityId") long activityId);

    /**
     * 活动当前 PUBLISHED 版本。
     */
    @Select("""
            SELECT * FROM activity_version
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId} AND status = 1
            LIMIT 1
            """)
    ActivityVersionPO findPublishedVersion(@Param("tenantId") long tenantId,
                                           @Param("activityId") long activityId);

    /**
     * 当前活动最大版本号。
     */
    @Select("""
            SELECT COALESCE(MAX(rule_version), 0) FROM activity_version
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId}
            """)
    int maxRuleVersion(@Param("tenantId") long tenantId,
                       @Param("activityId") long activityId);

    /**
     * 发布：当前 DRAFT 版本置 PUBLISHED。
     */
    @Update("""
            UPDATE activity_version
            SET status = 1, published_at = #{publishedAt}, published_by = #{publishedBy}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND id = #{id} AND status = 0
            """)
    int publish(@Param("tenantId") long tenantId,
                @Param("id") long id,
                @Param("publishedAt") LocalDateTime publishedAt,
                @Param("publishedBy") Long publishedBy);

    /**
     * 旧 PUBLISHED 版本置 RETIRED。
     */
    @Update("""
            UPDATE activity_version
            SET status = 2, retired_at = #{retiredAt}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId} AND status = 1
            """)
    int retirePublished(@Param("tenantId") long tenantId,
                        @Param("activityId") long activityId,
                        @Param("retiredAt") LocalDateTime retiredAt);
}
