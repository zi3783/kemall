package com.kemall.trade.order.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.trade.order.infrastructure.persistence.entity.AfterSaleLockPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 售后数量预留记录 Mapper。
 */
@Mapper
public interface AfterSaleLockMapper extends BaseMapper<AfterSaleLockPO> {

    /**
     * 按售后单号查询预留记录（按 orderItemId 升序）。
     */
    @Select("""
            SELECT * FROM after_sale_lock
            WHERE tenant_id = #{tenantId} AND aftersale_no = #{aftersaleNo}
            ORDER BY order_item_id ASC
            """)
    List<AfterSaleLockPO> selectByAftersaleNo(@Param("tenantId") long tenantId,
                                              @Param("aftersaleNo") String aftersaleNo);
}
