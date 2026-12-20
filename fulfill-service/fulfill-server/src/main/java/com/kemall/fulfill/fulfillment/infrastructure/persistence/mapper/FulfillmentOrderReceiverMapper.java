package com.kemall.fulfill.fulfillment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.fulfill.fulfillment.infrastructure.persistence.entity.FulfillmentOrderReceiverPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 履约单收货地址快照 Mapper。
 */
@Mapper
public interface FulfillmentOrderReceiverMapper extends BaseMapper<FulfillmentOrderReceiverPO> {

    /**
     * 批量按履约单查询（避免 N+1）。
     */
    @Select("""
            <script>
            SELECT * FROM fulfillment_order_receiver
            WHERE tenant_id = #{tenantId}
              AND fulfillment_order_id IN
              <foreach collection="fulfillmentOrderIds" item="fulfillmentOrderId" open="(" separator="," close=")">
                  #{fulfillmentOrderId}
              </foreach>
            </script>
            """)
    List<FulfillmentOrderReceiverPO> selectByFulfillmentOrderIds(
            @Param("tenantId") long tenantId,
            @Param("fulfillmentOrderIds") Collection<Long> fulfillmentOrderIds);
}
