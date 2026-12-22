package com.kemall.aftersale.aftersale.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.aftersale.infrastructure.persistence.entity.AftersaleOrderPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 售后主单 Mapper。
 */
@Mapper
public interface AftersaleOrderMapper extends BaseMapper<AftersaleOrderPO> {

    /**
     * 主单行锁（固定加锁顺序：主单 → 明细 → 包裹/验收）。
     */
    @Select("""
            SELECT * FROM aftersale_order
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND id = #{id}
            FOR UPDATE
            """)
    AftersaleOrderPO findByIdForUpdate(@Param("tenantId") long tenantId,
                                       @Param("shopId") long shopId,
                                       @Param("id") long id);

    /**
     * 乐观锁更新（version 条件），返回 0 表示并发修改。
     */
    @Update("""
            UPDATE aftersale_order
            SET status = #{po.status}, reason_code = #{po.reasonCode}, reason_desc = #{po.reasonDesc},
                reject_reason = #{po.rejectReason}, apply_amount = #{po.applyAmount},
                approved_amount = #{po.approvedAmount}, refunding_amount = #{po.refundingAmount},
                refunded_amount = #{po.refundedAmount}, version = version + 1,
                applied_at = #{po.appliedAt}, approved_at = #{po.approvedAt},
                completed_at = #{po.completedAt}, cancelled_at = #{po.cancelledAt}
            WHERE id = #{po.id} AND tenant_id = #{po.tenantId} AND shop_id = #{po.shopId}
              AND version = #{po.version}
            """)
    int updateWithVersion(@Param("po") AftersaleOrderPO po);
}
