package com.kemall.product.category.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.product.category.infrastructure.persistence.entity.ProductCategoryPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 分类 Mapper。
 */
@Mapper
public interface ProductCategoryMapper extends BaseMapper<ProductCategoryPO> {

    /**
     * 父节点变更后，批量重写自身与全部子孙节点的 path / level。
     *
     * <p>path 形如 {@code 0/100/101/}，用原前缀长度截断后拼接新前缀即可同时覆盖自身与子孙。</p>
     */
    @Update("""
            UPDATE product_category
            SET path = CONCAT(#{newPrefix}, SUBSTRING(path, CHAR_LENGTH(#{oldPrefix}) + 1)),
                level = level + #{levelDelta},
                updated_at = NOW()
            WHERE category_type = #{categoryType}
              AND tenant_id = #{tenantId}
              AND shop_id = #{shopId}
              AND deleted = 0
              AND path LIKE CONCAT(#{oldPrefix}, '%')
            """)
    int updateSubtreePath(@Param("categoryType") int categoryType,
                          @Param("tenantId") long tenantId,
                          @Param("shopId") long shopId,
                          @Param("oldPrefix") String oldPrefix,
                          @Param("newPrefix") String newPrefix,
                          @Param("levelDelta") int levelDelta);
}
