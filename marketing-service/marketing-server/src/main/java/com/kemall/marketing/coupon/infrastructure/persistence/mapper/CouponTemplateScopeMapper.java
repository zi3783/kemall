package com.kemall.marketing.coupon.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.CouponTemplateScopePO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 优惠券适用范围 Mapper。
 *
 * <p>保存范围采用全量覆盖：先按模板删除旧范围，再批量插入新范围。</p>
 */
@Mapper
public interface CouponTemplateScopeMapper extends BaseMapper<CouponTemplateScopePO> {

    @Select("""
            SELECT * FROM coupon_template_scope
            WHERE tenant_id = #{tenantId} AND template_id = #{templateId}
            ORDER BY id ASC
            """)
    List<CouponTemplateScopePO> findByTemplateId(@Param("tenantId") long tenantId,
                                                  @Param("templateId") long templateId);

    @Select("""
            DELETE FROM coupon_template_scope
            WHERE tenant_id = #{tenantId} AND template_id = #{templateId}
            """)
    int deleteByTemplateId(@Param("tenantId") long tenantId,
                           @Param("templateId") long templateId);

    @Insert("""
            <script>
            INSERT INTO coupon_template_scope
            (id, tenant_id, shop_id, template_id, scope_type, target_id, include_flag, created_at)
            VALUES
            <foreach collection="list" item="s" separator=",">
                (#{s.id}, #{s.tenantId}, #{s.shopId}, #{s.templateId}, #{s.scopeType}, #{s.targetId}, #{s.includeFlag}, NOW(3))
            </foreach>
            </script>
            """)
    int batchInsert(@Param("list") List<CouponTemplateScopePO> scopes);
}
