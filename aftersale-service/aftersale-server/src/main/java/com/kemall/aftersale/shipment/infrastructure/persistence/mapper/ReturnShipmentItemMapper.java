package com.kemall.aftersale.shipment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.shipment.infrastructure.persistence.entity.ReturnShipmentItemPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 退货包裹明细 Mapper。
 */
@Mapper
public interface ReturnShipmentItemMapper extends BaseMapper<ReturnShipmentItemPO> {

    /**
     * 包裹明细行锁（按 aftersale_item_id 升序）。
     */
    @Select("""
            SELECT * FROM aftersale_return_shipment_item
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND aftersale_id = #{aftersaleId}
              AND return_shipment_id = #{returnShipmentId}
            ORDER BY aftersale_item_id ASC
            FOR UPDATE
            """)
    List<ReturnShipmentItemPO> lockByShipmentId(@Param("tenantId") long tenantId,
                                                @Param("shopId") long shopId,
                                                @Param("aftersaleId") long aftersaleId,
                                                @Param("returnShipmentId") long returnShipmentId);

    /**
     * 跨包裹累计寄回数量（未取消包裹，按明细汇总）。
     */
    @Select("""
            SELECT i.aftersale_item_id AS item_id, SUM(i.return_qty) AS total_qty
            FROM aftersale_return_shipment_item i
            JOIN aftersale_return_shipment s
              ON s.tenant_id = i.tenant_id AND s.shop_id = i.shop_id
             AND s.aftersale_id = i.aftersale_id AND s.id = i.return_shipment_id
            WHERE i.tenant_id = #{tenantId} AND i.shop_id = #{shopId}
              AND i.aftersale_id = #{aftersaleId}
              AND s.status != 50
            GROUP BY i.aftersale_item_id
            """)
    List<Map<String, Object>> sumReturnedQtyByAftersale(@Param("tenantId") long tenantId,
                                                        @Param("shopId") long shopId,
                                                        @Param("aftersaleId") long aftersaleId);
}
