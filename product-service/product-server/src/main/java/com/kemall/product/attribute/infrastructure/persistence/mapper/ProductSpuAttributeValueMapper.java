package com.kemall.product.attribute.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.attribute.infrastructure.persistence.entity.ProductSpuAttributeValuePO;
import org.apache.ibatis.annotations.Mapper;

/**
 * SPU 属性值 Mapper。
 */
@Mapper
public interface ProductSpuAttributeValueMapper extends BaseMapper<ProductSpuAttributeValuePO> {
}
