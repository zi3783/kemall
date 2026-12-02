package com.kemall.product.media.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.media.infrastructure.persistence.entity.ProductMediaPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 商品媒体 Mapper。
 */
@Mapper
public interface ProductMediaMapper extends BaseMapper<ProductMediaPO> {
}
