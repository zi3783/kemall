package com.kemall.inventory.stock.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.inventory.stock.infrastructure.persistence.entity.InventoryStockPO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 库存主表 Mapper：唯一键查询、幂等初始化、原子条件更新。
 */
@Mapper
public interface InventoryStockMapper extends BaseMapper<InventoryStockPO> {

    /**
     * 按唯一键查询。
     */
    @Select("""
            SELECT * FROM inventory_stock
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND sku_id = #{skuId}
              AND warehouse_id = #{warehouseId}
            """)
    InventoryStockPO selectByKey(@Param("tenantId") long tenantId,
                                 @Param("shopId") long shopId,
                                 @Param("skuId") long skuId,
                                 @Param("warehouseId") long warehouseId);

    /**
     * 按唯一键加行锁查询（FOR UPDATE）。
     */
    @Select("""
            SELECT * FROM inventory_stock
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND sku_id = #{skuId}
              AND warehouse_id = #{warehouseId}
            FOR UPDATE
            """)
    InventoryStockPO selectByKeyForUpdate(@Param("tenantId") long tenantId,
                                          @Param("shopId") long shopId,
                                          @Param("skuId") long skuId,
                                          @Param("warehouseId") long warehouseId);

    /**
     * 幂等初始化：唯一键冲突时不修改已有数据。
     */
    @Insert("""
            INSERT INTO inventory_stock
                (id, tenant_id, shop_id, sku_id, warehouse_id, on_hand_qty, reserved_qty, safety_qty, version)
            VALUES
                (#{id}, #{tenantId}, #{shopId}, #{skuId}, #{warehouseId}, #{onHandQty}, 0, #{safetyQty}, 0)
            ON DUPLICATE KEY UPDATE id = id
            """)
    int insertIgnore(@Param("id") Long id,
                     @Param("tenantId") long tenantId,
                     @Param("shopId") long shopId,
                     @Param("skuId") long skuId,
                     @Param("warehouseId") long warehouseId,
                     @Param("onHandQty") long onHandQty,
                     @Param("safetyQty") long safetyQty);

    /**
     * 入库：实物在库原子累加，行锁保证并发，版本递增。
     */
    @Update("""
            UPDATE inventory_stock
            SET on_hand_qty = on_hand_qty + #{quantity},
                version = version + 1
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND sku_id = #{skuId}
              AND warehouse_id = #{warehouseId}
            """)
    int inboundByQty(@Param("tenantId") long tenantId,
                     @Param("shopId") long shopId,
                     @Param("skuId") long skuId,
                     @Param("warehouseId") long warehouseId,
                     @Param("quantity") long quantity);

    /**
     * 调整：实物在库原子增量，保证调整后 on_hand >= reserved + safety（可用量不透支）。
     */
    @Update("""
            UPDATE inventory_stock
            SET on_hand_qty = on_hand_qty + #{delta},
                version = version + 1
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND sku_id = #{skuId}
              AND warehouse_id = #{warehouseId}
              AND on_hand_qty + #{delta} >= reserved_qty + safety_qty
            """)
    int adjustByQty(@Param("tenantId") long tenantId,
                    @Param("shopId") long shopId,
                    @Param("skuId") long skuId,
                    @Param("warehouseId") long warehouseId,
                    @Param("delta") long delta);

    /**
     * 按主键 + 乐观锁版本更新安全库存。
     */
    @Update("""
            UPDATE inventory_stock
            SET safety_qty = #{safetyQty},
                version = version + 1
            WHERE tenant_id = #{tenantId}
              AND id = #{id}
              AND version = #{version}
            """)
    int updateSafetyWithVersion(@Param("tenantId") long tenantId,
                                @Param("id") Long id,
                                @Param("safetyQty") long safetyQty,
                                @Param("version") long version);

    /**
     * 预占：预占量原子累加，条件保证可用量（on_hand - reserved - safety）足以覆盖本次预占。
     */
    @Update("""
            UPDATE inventory_stock
            SET reserved_qty = reserved_qty + #{quantity},
                version = version + 1
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND sku_id = #{skuId}
              AND warehouse_id = #{warehouseId}
              AND on_hand_qty - reserved_qty - safety_qty >= #{quantity}
            """)
    int reserveByQty(@Param("tenantId") long tenantId,
                     @Param("shopId") long shopId,
                     @Param("skuId") long skuId,
                     @Param("warehouseId") long warehouseId,
                     @Param("quantity") long quantity);

    /**
     * 扣减：实物与预占同时减少，条件保证预占量足够（防负数，DB CHECK 兜底）。
     */
    @Update("""
            UPDATE inventory_stock
            SET on_hand_qty = on_hand_qty - #{quantity},
                reserved_qty = reserved_qty - #{quantity},
                version = version + 1
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND sku_id = #{skuId}
              AND warehouse_id = #{warehouseId}
              AND reserved_qty >= #{quantity}
            """)
    int deductByQty(@Param("tenantId") long tenantId,
                    @Param("shopId") long shopId,
                    @Param("skuId") long skuId,
                    @Param("warehouseId") long warehouseId,
                    @Param("quantity") long quantity);

    /**
     * 释放：仅减少预占量（release/expire 共用），条件保证预占量足够。
     */
    @Update("""
            UPDATE inventory_stock
            SET reserved_qty = reserved_qty - #{quantity},
                version = version + 1
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND sku_id = #{skuId}
              AND warehouse_id = #{warehouseId}
              AND reserved_qty >= #{quantity}
            """)
    int releaseByQty(@Param("tenantId") long tenantId,
                     @Param("shopId") long shopId,
                     @Param("skuId") long skuId,
                     @Param("warehouseId") long warehouseId,
                     @Param("quantity") long quantity);

    /**
     * 候选库存查询：按仓库集合 + SKU 集合取库存行（仓库归属即库存归属，复合外键保证）。
     */
    @Select("""
            <script>
            SELECT * FROM inventory_stock
            WHERE tenant_id = #{tenantId}
              AND warehouse_id IN
              <foreach collection='warehouseIds' item='wid' open='(' separator=',' close=')'>
                #{wid}
              </foreach>
              AND sku_id IN
              <foreach collection='skuIds' item='sid' open='(' separator=',' close=')'>
                #{sid}
              </foreach>
            </script>
            """)
    List<InventoryStockPO> selectByWarehousesAndSkus(@Param("tenantId") long tenantId,
                                                     @Param("warehouseIds") List<Long> warehouseIds,
                                                     @Param("skuIds") List<Long> skuIds);

    /**
     * 按 SKU 跨仓查询明细。
     */
    @Select("""
            SELECT * FROM inventory_stock
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND sku_id = #{skuId}
            ORDER BY warehouse_id ASC
            """)
    List<InventoryStockPO> selectBySku(@Param("tenantId") long tenantId,
                                       @Param("shopId") long shopId,
                                       @Param("skuId") long skuId);

    /**
     * 批量 SKU 跨仓查询（单条 IN SQL）。
     */
    @Select("""
            <script>
            SELECT * FROM inventory_stock
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND sku_id IN
              <foreach collection='skuIds' item='skuId' open='(' separator=',' close=')'>
                #{skuId}
              </foreach>
            ORDER BY sku_id ASC, warehouse_id ASC
            </script>
            """)
    List<InventoryStockPO> selectBySkus(@Param("tenantId") long tenantId,
                                        @Param("shopId") long shopId,
                                        @Param("skuIds") List<Long> skuIds);

    /**
     * 单 SKU 店铺可见库存：店铺级（shop_id=shopId）+ 同租户共享级（shop_id=0）。
     */
    @Select("""
            SELECT * FROM inventory_stock
            WHERE tenant_id = #{tenantId}
              AND shop_id IN (0, #{shopId})
              AND sku_id = #{skuId}
            ORDER BY warehouse_id ASC
            """)
    List<InventoryStockPO> selectVisibleBySku(@Param("tenantId") long tenantId,
                                              @Param("shopId") long shopId,
                                              @Param("skuId") long skuId);

    /**
     * 批量 SKU 店铺可见库存（单条 IN SQL）：店铺级 + 同租户共享级。
     */
    @Select("""
            <script>
            SELECT * FROM inventory_stock
            WHERE tenant_id = #{tenantId}
              AND shop_id IN (0, #{shopId})
              AND sku_id IN
              <foreach collection='skuIds' item='skuId' open='(' separator=',' close=')'>
                #{skuId}
              </foreach>
            ORDER BY sku_id ASC, warehouse_id ASC
            </script>
            """)
    List<InventoryStockPO> selectVisibleBySkus(@Param("tenantId") long tenantId,
                                               @Param("shopId") long shopId,
                                               @Param("skuIds") List<Long> skuIds);
}
