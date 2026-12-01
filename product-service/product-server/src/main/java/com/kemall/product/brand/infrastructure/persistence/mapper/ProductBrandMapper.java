package com.kemall.product.brand.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.brand.infrastructure.persistence.entity.ProductBrandPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 品牌 Mapper。
 */
@Mapper
public interface ProductBrandMapper extends BaseMapper<ProductBrandPO> {
}
