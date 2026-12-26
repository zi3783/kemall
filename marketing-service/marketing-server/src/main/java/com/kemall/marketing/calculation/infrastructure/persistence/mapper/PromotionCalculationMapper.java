package com.kemall.marketing.calculation.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.calculation.infrastructure.persistence.entity.PromotionCalculationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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
}
