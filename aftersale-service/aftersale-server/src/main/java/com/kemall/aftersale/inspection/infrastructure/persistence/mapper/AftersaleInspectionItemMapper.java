package com.kemall.aftersale.inspection.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.inspection.infrastructure.persistence.entity.AftersaleInspectionItemPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 验收商品明细 Mapper。
 */
@Mapper
public interface AftersaleInspectionItemMapper extends BaseMapper<AftersaleInspectionItemPO> {

    /**
     * 验收明细行锁（按 aftersale_item_id 升序）。
     */
    @Select("""
            SELECT * FROM aftersale_inspection_item
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND aftersale_id = #{aftersaleId}
              AND inspection_id = #{inspectionId}
            ORDER BY aftersale_item_id ASC
            FOR UPDATE
            """)
    List<AftersaleInspectionItemPO> lockByInspectionId(@Param("tenantId") long tenantId,
                                                       @Param("shopId") long shopId,
                                                       @Param("aftersaleId") long aftersaleId,
                                                       @Param("inspectionId") long inspectionId);
}
