package com.kemall.aftersale.refund.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.refund.infrastructure.persistence.entity.AftersaleRefundRecordPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 售后退款关联 Mapper。
 */
@Mapper
public interface AftersaleRefundRecordMapper extends BaseMapper<AftersaleRefundRecordPO> {
}
