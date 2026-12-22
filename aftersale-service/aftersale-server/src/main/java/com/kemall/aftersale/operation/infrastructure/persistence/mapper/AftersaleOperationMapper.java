package com.kemall.aftersale.operation.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.operation.infrastructure.persistence.entity.AftersaleOperationPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 售后命令幂等记录 Mapper。
 */
@Mapper
public interface AftersaleOperationMapper extends BaseMapper<AftersaleOperationPO> {
}
