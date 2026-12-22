package com.kemall.aftersale.aftersale.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.aftersale.aftersale.infrastructure.persistence.entity.AftersaleEvidencePO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 售后凭证 Mapper。
 */
@Mapper
public interface AftersaleEvidenceMapper extends BaseMapper<AftersaleEvidencePO> {
}
