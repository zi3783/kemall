package com.kemall.aftersale.refund.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.refund.infrastructure.persistence.entity.AftersaleRefundItemPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 售后退款商品关联明细 Mapper。
 */
@Mapper
public interface AftersaleRefundItemMapper extends BaseMapper<AftersaleRefundItemPO> {
}
