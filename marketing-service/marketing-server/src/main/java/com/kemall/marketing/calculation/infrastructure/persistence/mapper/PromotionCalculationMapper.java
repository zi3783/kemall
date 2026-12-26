package com.kemall.marketing.calculation.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.calculation.infrastructure.persistence.entity.PromotionCalculationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 营销计算快照 Mapper。
 */
@Mapper
public interface PromotionCalculationMapper extends BaseMapper<PromotionCalculationPO> {

    @Select("""
            SELECT * FROM promotion_calculation
            WHERE tenant_id = #{tenantId} AND calculation_no = #{calculationNo}
            """)
    PromotionCalculationPO findByCalculationNo(@Param("tenantId") long tenantId,
                                                @Param("calculationNo") String calculationNo);

    /**
     * 行锁读取（TCC 事务内作为第一把锁，固定加锁顺序的第一环）。
     */
    @Select("""
            SELECT * FROM promotion_calculation
            WHERE tenant_id = #{tenantId} AND calculation_no = #{calculationNo}
            FOR UPDATE
            """)
    PromotionCalculationPO findByCalculationNoForUpdate(@Param("tenantId") long tenantId,
                                                        @Param("calculationNo") String calculationNo);

    /**
     * 条件状态迁移。
     */
    @Update("""
            UPDATE promotion_calculation
            SET calculation_status = #{targetStatus}, confirmed_at = #{confirmedAt}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND calculation_no = #{calculationNo}
              AND calculation_status = #{expectedStatus}
            """)
    int updateStatus(@Param("tenantId") long tenantId,
                     @Param("calculationNo") String calculationNo,
                     @Param("expectedStatus") int expectedStatus,
                     @Param("targetStatus") int targetStatus,
                     @Param("confirmedAt") LocalDateTime confirmedAt);

    /**
     * 订单组维度失效：把该组下所有「试算/已锁定」快照置为已失效。
     */
    @Update("""
            UPDATE promotion_calculation
            SET calculation_status = 3, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND order_group_no = #{orderGroupNo}
              AND calculation_status IN (0, 1)
            """)
    int releaseByOrderGroup(@Param("tenantId") long tenantId,
                            @Param("orderGroupNo") String orderGroupNo);

    /**
     * 订单组维度确认使用（支付完成后核销）。
     */
    @Update("""
            UPDATE promotion_calculation
            SET calculation_status = 2, confirmed_at = #{confirmedAt}, updated_at = NOW(3)
            WHERE tenant_id = #{tenantId} AND order_group_no = #{orderGroupNo}
              AND calculation_status = 1
            """)
    int confirmByOrderGroup(@Param("tenantId") long tenantId,
                            @Param("orderGroupNo") String orderGroupNo,
                            @Param("confirmedAt") LocalDateTime confirmedAt);
}
