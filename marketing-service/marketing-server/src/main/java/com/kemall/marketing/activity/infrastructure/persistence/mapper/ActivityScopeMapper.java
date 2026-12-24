package com.kemall.marketing.activity.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.activity.infrastructure.persistence.entity.ActivityScopePO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 活动规则适用范围 Mapper。
 *
 * <p>保存范围采用全量覆盖：先按规则删除旧范围，再批量插入新范围。</p>
 */
@Mapper
public interface ActivityScopeMapper extends BaseMapper<ActivityScopePO> {

    /**
     * 查询某版本下所有规则的范围（批量加载，避免 N+1）。
     */
    @Select("""
            SELECT * FROM activity_scope
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId} AND rule_version = #{ruleVersion}
            ORDER BY rule_id ASC, id ASC
            """)
    List<ActivityScopePO> findByVersion(@Param("tenantId") long tenantId,
                                        @Param("activityId") long activityId,
                                        @Param("ruleVersion") int ruleVersion);

    /**
     * 查询某规则的范围。
     */
    @Select("""
            SELECT * FROM activity_scope
            WHERE tenant_id = #{tenantId} AND rule_id = #{ruleId}
            ORDER BY id ASC
            """)
    List<ActivityScopePO> findByRuleId(@Param("tenantId") long tenantId,
                                       @Param("ruleId") long ruleId);

    /**
     * 删除某规则的所有范围（全量覆盖前调用）。
     */
    @Delete("""
            DELETE FROM activity_scope
            WHERE tenant_id = #{tenantId} AND rule_id = #{ruleId}
            """)
    int deleteByRuleId(@Param("tenantId") long tenantId,
                       @Param("ruleId") long ruleId);

    /**
     * 删除某版本下所有范围（规则全量覆盖时联动删除）。
     */
    @Delete("""
            DELETE FROM activity_scope
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId} AND rule_version = #{ruleVersion}
            """)
    int deleteByVersion(@Param("tenantId") long tenantId,
                        @Param("activityId") long activityId,
                        @Param("ruleVersion") int ruleVersion);

    /**
     * 批量插入范围。
     */
    @Insert("""
            <script>
            INSERT INTO activity_scope
            (id, tenant_id, shop_id, activity_id, rule_version, rule_id, scope_type, target_id, include_flag, created_at)
            VALUES
            <foreach collection="list" item="s" separator=",">
                (#{s.id}, #{s.tenantId}, #{s.shopId}, #{s.activityId}, #{s.ruleVersion}, #{s.ruleId},
                 #{s.scopeType}, #{s.targetId}, #{s.includeFlag}, NOW(3))
            </foreach>
            </script>
            """)
    int batchInsert(@Param("list") List<ActivityScopePO> scopes);
}
