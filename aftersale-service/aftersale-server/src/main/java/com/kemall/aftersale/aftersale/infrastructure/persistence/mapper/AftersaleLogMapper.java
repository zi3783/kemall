package com.kemall.aftersale.aftersale.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.aftersale.infrastructure.persistence.entity.AftersaleLogPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 售后日志 Mapper。
 */
@Mapper
public interface AftersaleLogMapper extends BaseMapper<AftersaleLogPO> {
}
