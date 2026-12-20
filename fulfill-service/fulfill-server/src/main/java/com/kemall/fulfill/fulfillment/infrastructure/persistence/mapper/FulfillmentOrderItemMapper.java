package com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.FulfillmentOrderItemPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 履约商品明细 Mapper。
 */
@Mapper
public interface FulfillmentOrderItemMapper extends BaseMapper<FulfillmentOrderItemPO> {

    /**
     * 批量按履约单查询（避免 N+1），按 id 升序。
     */
    @Select("""
            <script>
            SELECT * FROM fulfillment_order_item
            WHERE tenant_id = #{tenantId}
              AND fulfillment_order_id IN
              <foreach collection="fulfillmentOrderIds" item="fulfillmentOrderId" open="(" separator="," close=")">
                  #{fulfillmentOrderId}
              </foreach>
            ORDER BY id ASC
            </script>
            """)
    List<FulfillmentOrderItemPO> selectByFulfillmentOrderIds(
            @Param("tenantId") long tenantId,
            @Param("fulfillmentOrderIds") Collection<Long> fulfillmentOrderIds);
}
