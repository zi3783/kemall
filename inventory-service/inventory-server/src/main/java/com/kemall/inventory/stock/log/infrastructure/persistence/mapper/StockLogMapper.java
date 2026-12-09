package com.kemall.inventory.stock.log.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.inventory.stock.log.infrastructure.persistence.entity.StockLogPO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 库存流水 Mapper（append-only：仅 INSERT + SELECT）。
 */
@Mapper
public interface StockLogMapper extends BaseMapper<StockLogPO> {

    /**
     * 批量插入流水（单条 INSERT ... VALUES (...), (...)）。
     */
    @Insert("""
            <script>
            INSERT INTO stock_log
                (id, tenant_id, shop_id, stock_shop_id, operation_id, operation_no,
                 sku_id, warehouse_id, biz_type, biz_no, operation_type,
                 change_on_hand, change_reserved,
                 before_on_hand, after_on_hand, before_reserved, after_reserved)
            VALUES
            <foreach collection='logs' item='log' separator=','>
                (#{log.id}, #{log.tenantId}, #{log.shopId}, #{log.stockShopId},
                 #{log.operationId}, #{log.operationNo},
                 #{log.skuId}, #{log.warehouseId}, #{log.bizType}, #{log.bizNo}, #{log.operationType},
                 #{log.changeOnHand}, #{log.changeReserved},
                 #{log.beforeOnHand}, #{log.afterOnHand}, #{log.beforeReserved}, #{log.afterReserved})
            </foreach>
            </script>
            """)
    int batchInsert(@Param("logs") List<StockLogPO> logs);

    /**
     * 按库存归属 + SKU 查询流水（按时间倒序）。
     */
    @Select("""
            SELECT * FROM stock_log
            WHERE tenant_id = #{tenantId}
              AND stock_shop_id = #{stockShopId}
              AND sku_id = #{skuId}
            ORDER BY created_at DESC, id DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<StockLogPO> selectBySku(@Param("tenantId") long tenantId,
                                 @Param("stockShopId") long stockShopId,
                                 @Param("skuId") long skuId,
                                 @Param("size") long size,
                                 @Param("offset") long offset);

    @Select("""
            SELECT COUNT(*) FROM stock_log
            WHERE tenant_id = #{tenantId}
              AND stock_shop_id = #{stockShopId}
              AND sku_id = #{skuId}
            """)
    long countBySku(@Param("tenantId") long tenantId,
                    @Param("stockShopId") long stockShopId,
                    @Param("skuId") long skuId);

    /**
     * 按仓库查询流水。
     */
    @Select("""
            SELECT * FROM stock_log
            WHERE tenant_id = #{tenantId}
              AND warehouse_id = #{warehouseId}
            ORDER BY created_at DESC, id DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<StockLogPO> selectByWarehouse(@Param("tenantId") long tenantId,
                                       @Param("warehouseId") long warehouseId,
                                       @Param("size") long size,
                                       @Param("offset") long offset);

    @Select("""
            SELECT COUNT(*) FROM stock_log
            WHERE tenant_id = #{tenantId}
              AND warehouse_id = #{warehouseId}
            """)
    long countByWarehouse(@Param("tenantId") long tenantId,
                          @Param("warehouseId") long warehouseId);

    /**
     * 按业务单号查询流水。
     */
    @Select("""
            SELECT * FROM stock_log
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND biz_type = #{bizType}
              AND biz_no = #{bizNo}
            ORDER BY created_at ASC, id ASC
            """)
    List<StockLogPO> selectByBizNo(@Param("tenantId") long tenantId,
                                   @Param("shopId") long shopId,
                                   @Param("bizType") String bizType,
                                   @Param("bizNo") String bizNo);

    /**
     * 按操作编号查询流水。
     */
    @Select("""
            SELECT * FROM stock_log
            WHERE tenant_id = #{tenantId}
              AND operation_no = #{operationNo}
            ORDER BY created_at ASC, id ASC
            """)
    List<StockLogPO> selectByOperationNo(@Param("tenantId") long tenantId,
                                         @Param("operationNo") String operationNo);

    /**
     * 按操作类型查询流水。
     */
    @Select("""
            SELECT * FROM stock_log
            WHERE tenant_id = #{tenantId}
              AND operation_type = #{operationType}
            ORDER BY created_at DESC, id DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<StockLogPO> selectByOperationType(@Param("tenantId") long tenantId,
                                           @Param("operationType") String operationType,
                                           @Param("size") long size,
                                           @Param("offset") long offset);

    @Select("""
            SELECT COUNT(*) FROM stock_log
            WHERE tenant_id = #{tenantId}
              AND operation_type = #{operationType}
            """)
    long countByOperationType(@Param("tenantId") long tenantId,
                              @Param("operationType") String operationType);

    /**
     * 按操作结果查询流水（JOIN stock_operation 按操作状态过滤）。
     */
    @Select("""
            SELECT l.* FROM stock_log l
            JOIN stock_operation o ON o.tenant_id = l.tenant_id AND o.id = l.operation_id
            WHERE l.tenant_id = #{tenantId}
              AND o.status = #{status}
            ORDER BY l.created_at DESC, l.id DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<StockLogPO> selectByOperationResult(@Param("tenantId") long tenantId,
                                             @Param("status") int status,
                                             @Param("size") long size,
                                             @Param("offset") long offset);

    @Select("""
            SELECT COUNT(*) FROM stock_log l
            JOIN stock_operation o ON o.tenant_id = l.tenant_id AND o.id = l.operation_id
            WHERE l.tenant_id = #{tenantId}
              AND o.status = #{status}
            """)
    long countByOperationResult(@Param("tenantId") long tenantId,
                                @Param("status") int status);
}
