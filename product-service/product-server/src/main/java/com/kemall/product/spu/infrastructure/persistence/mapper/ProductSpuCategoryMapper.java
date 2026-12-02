package com.kemall.product.spu.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.spu.infrastructure.persistence.entity.ProductSpuCategoryPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * SPU 分类关联 Mapper。
 */
@Mapper
public interface ProductSpuCategoryMapper extends BaseMapper<ProductSpuCategoryPO> {
}
