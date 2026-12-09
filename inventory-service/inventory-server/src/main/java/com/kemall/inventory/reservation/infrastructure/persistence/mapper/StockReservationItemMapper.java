package com.kemall.inventory.reservation.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.inventory.reservation.infrastructure.persistence.entity.StockReservationItemPO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 预占明细 Mapper。
 */
@Mapper
public interface StockReservationItemMapper extends BaseMapper<StockReservationItemPO> {

    /**
     * 按预占主记录查询明细。
     */
    @Select("""
            SELECT * FROM stock_reservation_item
            WHERE tenant_id = #{tenantId}
              AND reservation_id = #{reservationId}
            ORDER BY id ASC
            """)
    List<StockReservationItemPO> selectByReservationId(@Param("tenantId") long tenantId,
                                                       @Param("reservationId") long reservationId);

    /**
     * 批量插入明细（单条 INSERT ... VALUES (...), (...)）。
     */
    @Insert("""
            <script>
            INSERT INTO stock_reservation_item
                (id, tenant_id, reservation_id, order_line_no, stock_id, sku_id, warehouse_id, shop_id, quantity)
            VALUES
            <foreach collection='items' item='item' separator=','>
                (#{item.id}, #{item.tenantId}, #{item.reservationId}, #{item.orderLineNo},
                 #{item.stockId}, #{item.skuId}, #{item.warehouseId}, #{item.shopId}, #{item.quantity})
            </foreach>
            </script>
            """)
    int batchInsert(@Param("items") List<StockReservationItemPO> items);
}
