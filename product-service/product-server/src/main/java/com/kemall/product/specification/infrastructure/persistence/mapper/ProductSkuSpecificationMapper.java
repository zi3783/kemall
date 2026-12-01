package com.kemall.product.specification.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.specification.infrastructure.persistence.entity.ProductSkuSpecificationPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * SKU 规格绑定 Mapper。
 */
@Mapper
public interface ProductSkuSpecificationMapper extends BaseMapper<ProductSkuSpecificationPO> {
}
