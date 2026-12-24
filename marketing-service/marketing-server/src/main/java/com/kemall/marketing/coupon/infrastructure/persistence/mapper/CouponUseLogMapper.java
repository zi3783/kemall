package com.kemall.marketing.coupon.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.CouponUseLogPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 优惠券操作审计日志 Mapper（append-only）。
 */
@Mapper
public interface CouponUseLogMapper extends BaseMapper<CouponUseLogPO> {
}
