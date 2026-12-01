package com.kemall.product.attribute.domain.repository;

import com.kemall.product.api.dto.attribute.AttributeOption;
import com.kemall.product.attribute.domain.model.Attribute;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 属性定义仓储端口。
 */
public interface AttributeRepository {

    /** 全局按 ID 查询（不限作用域）。 */
    Optional<Attribute> findById(Long id);

    /** 按精确作用域查询（管理操作使用）。 */
    Optional<Attribute> findByScope(int scope, long tenantId, long shopId, Long id);

    /** 查询店铺可用属性：平台属性 OR 本店铺属性。 */
    Optional<Attribute> findUsable(long tenantId, long shopId, Long id);

    /** 批量查询店铺可用属性。 */
    List<Attribute> findUsableByIds(long tenantId, long shopId, Collection<Long> ids);

    /** 精确作用域分页（管理列表）。 */
    List<Attribute> findPage(int scope, long tenantId, long shopId,
                             Integer status, Integer inputType, String keyword,
                             long offset, int size);

    long count(int scope, long tenantId, long shopId,
               Integer status, Integer inputType, String keyword);

    /** 店铺可用属性分页（含平台属性 + 本店铺属性）。 */
    List<Attribute> findUsablePage(long tenantId, long shopId,
                                   Integer status, Integer inputType, String keyword,
                                   long offset, int size);

    long countUsable(long tenantId, long shopId,
                     Integer status, Integer inputType, String keyword);

    boolean existsByCode(int scope, long tenantId, long shopId, String attributeCode, Long excludeId);

    void insert(Attribute attribute);

    void updateBasic(Long id, String attributeName, Integer inputType, List<AttributeOption> options,
                     Integer required, Integer searchable, Integer filterable);

    void updateStatus(Long id, Integer status);

    void softDelete(Long id);
}
