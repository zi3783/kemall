package com.kemall.marketing.activity.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.activity.infrastructure.persistence.entity.ActivityRulePO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 活动规则 Mapper。
 *
 * <p>保存规则采用全量覆盖：先按版本删除旧规则，再批量插入新规则。
 * 仅 DRAFT 版本可操作（由应用层校验版本状态）。</p>
 */
@Mapper
public interface ActivityRuleMapper extends BaseMapper<ActivityRulePO> {

    /**
     * 查询某版本下的所有规则（按 priority 升序）。
     */
    @Select("""
            SELECT * FROM activity_rule
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId} AND rule_version = #{ruleVersion}
            ORDER BY priority ASC, id ASC
            """)
    List<ActivityRulePO> findByVersion(@Param("tenantId") long tenantId,
                                       @Param("activityId") long activityId,
                                       @Param("ruleVersion") int ruleVersion);

    /**
     * 删除某版本下的所有规则（全量覆盖前调用）。
     */
    @Delete("""
            DELETE FROM activity_rule
            WHERE tenant_id = #{tenantId} AND activity_id = #{activityId} AND rule_version = #{ruleVersion}
            """)
    int deleteByVersion(@Param("tenantId") long tenantId,
                        @Param("activityId") long activityId,
                        @Param("ruleVersion") int ruleVersion);

    /**
     * 批量插入规则。
     */
    @Insert("""
            <script>
            INSERT INTO activity_rule
            (id, tenant_id, shop_id, activity_id, rule_version, rule_type, threshold_amount,
             discount_amount, discount_rate, max_discount_amount, priority, created_at)
            VALUES
            <foreach collection="list" item="r" separator=",">
                (#{r.id}, #{r.tenantId}, #{r.shopId}, #{r.activityId}, #{r.ruleVersion}, #{r.ruleType},
                 #{r.thresholdAmount}, #{r.discountAmount}, #{r.discountRate}, #{r.maxDiscountAmount},
                 #{r.priority}, NOW(3))
            </foreach>
            </script>
            """)
    int batchInsert(@Param("list") List<ActivityRulePO> rules);
}
