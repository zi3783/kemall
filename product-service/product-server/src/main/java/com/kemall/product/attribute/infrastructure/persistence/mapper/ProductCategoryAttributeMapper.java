package com.kemall.product.attribute.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.attribute.infrastructure.persistence.entity.ProductCategoryAttributePO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 分类-属性关联 Mapper。
 */
@Mapper
public interface ProductCategoryAttributeMapper extends BaseMapper<ProductCategoryAttributePO> {
}
