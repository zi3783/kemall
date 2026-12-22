package com.kemall.aftersale.stock.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.stock.infrastructure.persistence.entity.AftersaleInventoryRecordPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 售后库存操作关联 Mapper。
 */
@Mapper
public interface AftersaleInventoryRecordMapper extends BaseMapper<AftersaleInventoryRecordPO> {
}
