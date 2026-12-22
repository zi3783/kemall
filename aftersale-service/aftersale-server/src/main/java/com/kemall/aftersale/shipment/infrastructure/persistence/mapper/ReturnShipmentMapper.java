package com.kemall.aftersale.shipment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.shipment.infrastructure.persistence.entity.ReturnShipmentPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 退货包裹 Mapper。
 */
@Mapper
public interface ReturnShipmentMapper extends BaseMapper<ReturnShipmentPO> {

    /**
     * 包裹行锁（加锁顺序：主单 → 明细 → 包裹）。
     */
    @Select("""
            SELECT * FROM aftersale_return_shipment
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
            FOR UPDATE
            """)
    ReturnShipmentPO findByIdForUpdate(@Param("tenantId") long tenantId,
                                       @Param("shopId") long shopId,
                                       @Param("id") long id);
}
