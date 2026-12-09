package com.kemall.inventory.stock.operation.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.inventory.stock.operation.infrastructure.persistence.entity.StockOperationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 库存操作 Mapper。
 */
@Mapper
public interface StockOperationMapper extends BaseMapper<StockOperationPO> {

    /**
     * 按幂等键查询（同租户 + 店铺 + 幂等键唯一）。
     */
    @Select("""
            SELECT * FROM stock_operation
            WHERE tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND idempotency_key = #{idempotencyKey}
            LIMIT 1
            """)
    StockOperationPO selectByIdempotencyKey(@Param("tenantId") long tenantId,
                                            @Param("shopId") long shopId,
                                            @Param("idempotencyKey") String idempotencyKey);

    /**
     * 按操作编号查询。
     */
    @Select("""
            SELECT * FROM stock_operation
            WHERE tenant_id = #{tenantId}
              AND operation_no = #{operationNo}
            LIMIT 1
            """)
    StockOperationPO selectByOperationNo(@Param("tenantId") long tenantId,
                                         @Param("operationNo") String operationNo);

    /**
     * MySQL 命名锁：跨实例串行化同一幂等键的操作。
     */
    @Select("SELECT GET_LOCK(#{key}, #{timeoutSeconds})")
    Integer getLock(@Param("key") String key, @Param("timeoutSeconds") int timeoutSeconds);

    @Select("SELECT RELEASE_LOCK(#{key})")
    Integer releaseLock(@Param("key") String key);
}
