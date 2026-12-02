package com.kemall.product.spu.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.spu.infrastructure.persistence.entity.ProductSpuPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * SPU Mapper。
 */
@Mapper
public interface ProductSpuMapper extends BaseMapper<ProductSpuPO> {
}
