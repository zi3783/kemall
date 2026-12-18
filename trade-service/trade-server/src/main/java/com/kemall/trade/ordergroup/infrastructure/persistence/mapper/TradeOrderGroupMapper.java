package com.kemall.trade.ordergroup.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trade.ordergroup.infrastructure.persistence.entity.TradeOrderGroupPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 订单组 Mapper。
 */
@Mapper
public interface TradeOrderGroupMapper extends BaseMapper<TradeOrderGroupPO> {

    @Select("""
            SELECT * FROM trade_order_group
            WHERE tenant_id = #{tenantId} AND group_no = #{groupNo}
            LIMIT 1
            """)
    TradeOrderGroupPO selectByGroupNo(@Param("tenantId") long tenantId, @Param("groupNo") String groupNo);

    @Select("""
            SELECT * FROM trade_order_group
            WHERE tenant_id = #{tenantId} AND group_no = #{groupNo}
            LIMIT 1
            FOR UPDATE
            """)
    TradeOrderGroupPO selectByGroupNoForUpdate(@Param("tenantId") long tenantId,
                                               @Param("groupNo") String groupNo);

    @Select("""
            SELECT * FROM trade_order_group
            WHERE tenant_id = #{tenantId} AND id = #{groupId}
            LIMIT 1
            FOR UPDATE
            """)
    TradeOrderGroupPO selectByIdForUpdate(@Param("tenantId") long tenantId, @Param("groupId") long groupId);
}
