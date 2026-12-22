package com.kemall.aftersale.shipment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.shipment.infrastructure.persistence.entity.ReturnLogisticsTrackPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 退货物流轨迹 Mapper。
 */
@Mapper
public interface ReturnLogisticsTrackMapper extends BaseMapper<ReturnLogisticsTrackPO> {
}
