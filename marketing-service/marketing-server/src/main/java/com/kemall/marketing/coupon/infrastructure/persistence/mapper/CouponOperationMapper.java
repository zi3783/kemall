package com.kemall.marketing.coupon.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.CouponOperationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 优惠券操作幂等记录 Mapper。
 */
@Mapper
public interface CouponOperationMapper extends BaseMapper<CouponOperationPO> {

    @Select("""
            SELECT * FROM coupon_operation
            WHERE tenant_id = #{tenantId} AND operation_type = #{operationType}
              AND idempotency_key = #{idempotencyKey}
            """)
    CouponOperationPO findByIdempotencyKey(@Param("tenantId") long tenantId,
                                           @Param("operationType") int operationType,
                                           @Param("idempotencyKey") String idempotencyKey);
}
