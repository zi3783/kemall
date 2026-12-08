package com.kemall.inventory.warehouse.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.inventory.warehouse.infrastructure.persistence.entity.WarehousePO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 仓库主表 Mapper。
 */
@Mapper
public interface WarehouseMapper extends BaseMapper<WarehousePO> {
}
