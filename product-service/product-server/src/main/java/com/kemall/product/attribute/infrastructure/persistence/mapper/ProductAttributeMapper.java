package com.kemall.product.attribute.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.attribute.infrastructure.persistence.entity.ProductAttributePO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 属性定义 Mapper。
 */
@Mapper
public interface ProductAttributeMapper extends BaseMapper<ProductAttributePO> {
}
