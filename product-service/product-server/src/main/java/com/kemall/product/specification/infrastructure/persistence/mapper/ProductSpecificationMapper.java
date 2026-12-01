package com.kemall.product.specification.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.specification.infrastructure.persistence.entity.ProductSpecificationPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 规格维度 Mapper。
 */
@Mapper
public interface ProductSpecificationMapper extends BaseMapper<ProductSpecificationPO> {
}
