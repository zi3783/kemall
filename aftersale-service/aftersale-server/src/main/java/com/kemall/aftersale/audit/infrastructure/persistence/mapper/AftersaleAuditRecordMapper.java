package com.kemall.aftersale.audit.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.audit.infrastructure.persistence.entity.AftersaleAuditRecordPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 审核记录 Mapper。
 */
@Mapper
public interface AftersaleAuditRecordMapper extends BaseMapper<AftersaleAuditRecordPO> {

    /**
     * 当前最大审核轮次（无记录返回 0）。
     */
    @Select("""
            SELECT COALESCE(MAX(audit_round), 0) FROM aftersale_audit_record
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND aftersale_id = #{aftersaleId}
            """)
    int maxAuditRound(@Param("tenantId") long tenantId,
                      @Param("shopId") long shopId,
                      @Param("aftersaleId") long aftersaleId);
}
