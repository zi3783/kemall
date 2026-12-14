package com.kemall.inventory.reservation.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.inventory.reservation.infrastructure.persistence.entity.StockReservationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 预占主记录 Mapper。
 */
@Mapper
public interface StockReservationMapper extends BaseMapper<StockReservationPO> {

    /**
     * 按预占编号查询。
     */
    @Select("""
            SELECT * FROM stock_reservation
            WHERE tenant_id = #{tenantId}
              AND reservation_no = #{reservationNo}
            LIMIT 1
            """)
    StockReservationPO selectByReservationNo(@Param("tenantId") long tenantId,
                                             @Param("reservationNo") String reservationNo);

    /**
     * 按订单号查询。
     */
    @Select("""
            SELECT * FROM stock_reservation
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND order_no = #{orderNo}
            LIMIT 1
            """)
    StockReservationPO selectByOrderNo(@Param("tenantId") long tenantId,
                                       @Param("shopId") long shopId,
                                       @Param("orderNo") String orderNo);

    /**
     * 按预占编号加行锁查询（串行化状态迁移，防并发双重扣减/释放）。
     */
    @Select("""
            SELECT * FROM stock_reservation
            WHERE tenant_id = #{tenantId}
              AND reservation_no = #{reservationNo}
            LIMIT 1
            FOR UPDATE
            """)
    StockReservationPO selectByReservationNoForUpdate(@Param("tenantId") long tenantId,
                                                      @Param("reservationNo") String reservationNo);

    /**
     * 按订单号加行锁查询（TCC Confirm/Cancel 串行化状态迁移）。
     */
    @Select("""
            SELECT * FROM stock_reservation
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND order_no = #{orderNo}
            LIMIT 1
            FOR UPDATE
            """)
    StockReservationPO selectByOrderNoForUpdate(@Param("tenantId") long tenantId,
                                                @Param("shopId") long shopId,
                                                @Param("orderNo") String orderNo);

    /**
     * 游标分页扫描已过期的预占中记录（status=1, expire_at &lt; now）。
     * 利用 idx_expire_status(status, expire_at, id) 索引，按 id 升序避免深翻页。
     */
    @Select("""
            SELECT * FROM stock_reservation
            WHERE status = 1
              AND expire_at < NOW(3)
              AND id > #{lastId}
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<StockReservationPO> scanExpired(@Param("lastId") long lastId, @Param("limit") int limit);

    /**
     * 统计已过期的预占中记录数量（status=1, expire_at < now），供监控端点使用。
     */
    @Select("""
            SELECT COUNT(*) FROM stock_reservation
            WHERE status = 1
              AND expire_at < NOW(3)
            """)
    long countExpired();
}
