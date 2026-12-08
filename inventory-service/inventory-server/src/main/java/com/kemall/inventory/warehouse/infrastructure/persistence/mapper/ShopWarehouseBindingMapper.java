package com.kemall.inventory.warehouse.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.inventory.warehouse.infrastructure.persistence.entity.ShopWarehouseBindingPO;
import com.kemall.inventory.warehouse.infrastructure.persistence.entity.ShopWarehouseViewPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 店铺仓库绑定 Mapper。
 */
@Mapper
public interface ShopWarehouseBindingMapper extends BaseMapper<ShopWarehouseBindingPO> {

    /**
     * 店铺可用仓库：绑定启用 + 仓库启用，按优先级升序。
     */
    @Select("""
            SELECT b.id            AS bindingId,
                   b.warehouse_id   AS warehouseId,
                   w.warehouse_code AS warehouseCode,
                   w.warehouse_name AS warehouseName,
                   w.warehouse_type AS warehouseType,
                   b.priority       AS priority,
                   b.is_default     AS isDefault
            FROM shop_warehouse_binding b
            JOIN warehouse w ON w.tenant_id = b.tenant_id AND w.id = b.warehouse_id
            WHERE b.tenant_id = #{tenantId}
              AND b.shop_id = #{shopId}
              AND b.status = 1
              AND w.status = 1
            ORDER BY b.priority ASC, b.id ASC
            """)
    List<ShopWarehouseViewPO> selectAvailable(@Param("tenantId") long tenantId,
                                              @Param("shopId") long shopId);

    /**
     * 店铺默认仓库：绑定启用 + 仓库启用 + 默认标记。
     */
    @Select("""
            SELECT b.id            AS bindingId,
                   b.warehouse_id   AS warehouseId,
                   w.warehouse_code AS warehouseCode,
                   w.warehouse_name AS warehouseName,
                   w.warehouse_type AS warehouseType,
                   b.priority       AS priority,
                   b.is_default     AS isDefault
            FROM shop_warehouse_binding b
            JOIN warehouse w ON w.tenant_id = b.tenant_id AND w.id = b.warehouse_id
            WHERE b.tenant_id = #{tenantId}
              AND b.shop_id = #{shopId}
              AND b.status = 1
              AND w.status = 1
              AND b.is_default = 1
            LIMIT 1
            """)
    ShopWarehouseViewPO selectDefault(@Param("tenantId") long tenantId,
                                      @Param("shopId") long shopId);

    /**
     * MySQL 命名锁：跨实例串行化同一店铺的默认仓库设置。
     */
    @Select("SELECT GET_LOCK(#{key}, #{timeoutSeconds})")
    Integer getLock(@Param("key") String key, @Param("timeoutSeconds") int timeoutSeconds);

    @Select("SELECT RELEASE_LOCK(#{key})")
    Integer releaseLock(@Param("key") String key);
}
