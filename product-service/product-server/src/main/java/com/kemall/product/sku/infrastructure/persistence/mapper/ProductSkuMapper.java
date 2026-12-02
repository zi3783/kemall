package com.kemall.product.sku.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.sku.infrastructure.persistence.entity.ProductSkuPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * SKU Mapper。
 */
@Mapper
public interface ProductSkuMapper extends BaseMapper<ProductSkuPO> {
}
