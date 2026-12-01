package com.kemall.product.specification.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.specification.infrastructure.persistence.entity.ProductSpecificationValuePO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 规格值 Mapper。
 */
@Mapper
public interface ProductSpecificationValueMapper extends BaseMapper<ProductSpecificationValuePO> {
}
