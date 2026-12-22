package com.kemall.aftersale.inspection.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.inspection.infrastructure.persistence.entity.AftersaleInspectionPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 验收记录 Mapper。
 */
@Mapper
public interface AftersaleInspectionMapper extends BaseMapper<AftersaleInspectionPO> {

    /**
     * 验收记录行锁（加锁顺序：主单 → 明细 → 包裹 → 验收）。
     */
    @Select("""
            SELECT * FROM aftersale_inspection
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
            FOR UPDATE
            """)
    AftersaleInspectionPO findByIdForUpdate(@Param("tenantId") long tenantId,
                                            @Param("shopId") long shopId,
                                            @Param("id") long id);

    /**
     * 当前最大验收轮次（无记录返回 0）。
     */
    @Select("""
            SELECT COALESCE(MAX(inspection_round), 0) FROM aftersale_inspection
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND return_shipment_id = #{returnShipmentId}
            """)
    int maxInspectionRound(@Param("tenantId") long tenantId,
                           @Param("shopId") long shopId,
                           @Param("returnShipmentId") long returnShipmentId);
}
