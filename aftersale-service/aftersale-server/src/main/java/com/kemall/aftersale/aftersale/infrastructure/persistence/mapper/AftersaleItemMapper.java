package com.kemall.aftersale.aftersale.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.aftersale.infrastructure.persistence.entity.AftersaleItemPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 售后商品明细 Mapper。
 */
@Mapper
public interface AftersaleItemMapper extends BaseMapper<AftersaleItemPO> {

    /**
     * 锁定售后单全部明细行（主单锁之后再锁明细，防死锁固定顺序）。
     */
    @Select("""
            SELECT * FROM aftersale_item
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND aftersale_id = #{aftersaleId}
            ORDER BY id ASC
            FOR UPDATE
            """)
    List<AftersaleItemPO> lockByAftersaleId(@Param("tenantId") long tenantId,
                                            @Param("shopId") long shopId,
                                            @Param("aftersaleId") long aftersaleId);

    /**
     * 按 ID 升序查询明细。
     */
    @Select("""
            SELECT * FROM aftersale_item
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND aftersale_id = #{aftersaleId}
            ORDER BY id ASC
            """)
    List<AftersaleItemPO> findByAftersaleId(@Param("tenantId") long tenantId,
                                            @Param("shopId") long shopId,
                                            @Param("aftersaleId") long aftersaleId);
}
