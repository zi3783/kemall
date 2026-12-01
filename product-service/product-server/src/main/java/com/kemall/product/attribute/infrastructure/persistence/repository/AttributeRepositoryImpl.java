package com.kemall.product.attribute.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.product.api.dto.attribute.AttributeOption;
import com.kemall.product.attribute.domain.model.Attribute;
import com.kemall.product.attribute.domain.repository.AttributeRepository;
import com.kemall.product.attribute.infrastructure.persistence.entity.ProductAttributePO;
import com.kemall.product.attribute.infrastructure.persistence.mapper.ProductAttributeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 属性定义仓储实现（options_json 与 List&lt;AttributeOption&gt; 互转）。
 */
@Repository
@RequiredArgsConstructor
public class AttributeRepositoryImpl implements AttributeRepository {

    private static final int SCOPE_PLATFORM = 1;

    private static final int SCOPE_SHOP = 2;

    private static final TypeReference<List<AttributeOption>> OPTIONS_TYPE = new TypeReference<>() {
    };

    private final ProductAttributeMapper attributeMapper;

    private final ObjectMapper objectMapper;

    @Override
    public Optional<Attribute> findById(Long id) {
        return Optional.ofNullable(attributeMapper.selectById(id)).map(this::toDomain);
    }

    @Override
    public Optional<Attribute> findByScope(int scope, long tenantId, long shopId, Long id) {
        return Optional.ofNullable(attributeMapper.selectOne(
                        Wrappers.<ProductAttributePO>lambdaQuery()
                                .eq(ProductAttributePO::getId, id)
                                .eq(ProductAttributePO::getAttributeScope, scope)
                                .eq(ProductAttributePO::getTenantId, tenantId)
                                .eq(ProductAttributePO::getShopId, shopId)))
                .map(this::toDomain);
    }

    @Override
    public Optional<Attribute> findUsable(long tenantId, long shopId, Long id) {
        return Optional.ofNullable(attributeMapper.selectOne(
                        usableQuery(tenantId, shopId).eq(ProductAttributePO::getId, id)))
                .map(this::toDomain);
    }

    @Override
    public List<Attribute> findUsableByIds(long tenantId, long shopId, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return attributeMapper.selectList(usableQuery(tenantId, shopId)
                        .in(ProductAttributePO::getId, ids))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<Attribute> findPage(int scope, long tenantId, long shopId,
                                    Integer status, Integer inputType, String keyword,
                                    long offset, int size) {
        Page<ProductAttributePO> page = Page.of(offset / size + 1, size);
        LambdaQueryWrapper<ProductAttributePO> query = baseFilter(status, inputType, keyword)
                .eq(ProductAttributePO::getAttributeScope, scope)
                .eq(ProductAttributePO::getTenantId, tenantId)
                .eq(ProductAttributePO::getShopId, shopId)
                .orderByAsc(ProductAttributePO::getId);
        return attributeMapper.selectPage(page, query)
                .getRecords()
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long count(int scope, long tenantId, long shopId,
                      Integer status, Integer inputType, String keyword) {
        Long total = attributeMapper.selectCount(baseFilter(status, inputType, keyword)
                .eq(ProductAttributePO::getAttributeScope, scope)
                .eq(ProductAttributePO::getTenantId, tenantId)
                .eq(ProductAttributePO::getShopId, shopId));
        return total == null ? 0L : total;
    }

    @Override
    public List<Attribute> findUsablePage(long tenantId, long shopId,
                                          Integer status, Integer inputType, String keyword,
                                          long offset, int size) {
        Page<ProductAttributePO> page = Page.of(offset / size + 1, size);
        LambdaQueryWrapper<ProductAttributePO> query = baseFilter(status, inputType, keyword);
        applyUsable(query, tenantId, shopId);
        query.orderByAsc(ProductAttributePO::getAttributeScope)
                .orderByAsc(ProductAttributePO::getId);
        return attributeMapper.selectPage(page, query)
                .getRecords()
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countUsable(long tenantId, long shopId,
                            Integer status, Integer inputType, String keyword) {
        LambdaQueryWrapper<ProductAttributePO> query = baseFilter(status, inputType, keyword);
        applyUsable(query, tenantId, shopId);
        Long total = attributeMapper.selectCount(query);
        return total == null ? 0L : total;
    }

    @Override
    public boolean existsByCode(int scope, long tenantId, long shopId, String attributeCode, Long excludeId) {
        Long total = attributeMapper.selectCount(Wrappers.<ProductAttributePO>lambdaQuery()
                .eq(ProductAttributePO::getAttributeScope, scope)
                .eq(ProductAttributePO::getTenantId, tenantId)
                .eq(ProductAttributePO::getShopId, shopId)
                .eq(ProductAttributePO::getAttributeCode, attributeCode)
                .ne(excludeId != null, ProductAttributePO::getId, excludeId));
        return total != null && total > 0;
    }

    @Override
    public void insert(Attribute attribute) {
        ProductAttributePO po = new ProductAttributePO();
        po.setId(attribute.getId());
        po.setAttributeScope(attribute.getAttributeScope());
        po.setTenantId(attribute.getTenantId());
        po.setShopId(attribute.getShopId());
        po.setAttributeCode(attribute.getAttributeCode());
        po.setAttributeName(attribute.getAttributeName());
        po.setInputType(attribute.getInputType());
        po.setOptionsJson(writeOptions(attribute.getOptions()));
        po.setRequired(attribute.getRequired());
        po.setSearchable(attribute.getSearchable());
        po.setFilterable(attribute.getFilterable());
        po.setStatus(attribute.getStatus());
        po.setDeleted(0);
        attributeMapper.insert(po);
        attribute.setCreatedAt(po.getCreatedAt());
        attribute.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public void updateBasic(Long id, String attributeName, Integer inputType, List<AttributeOption> options,
                            Integer required, Integer searchable, Integer filterable) {
        attributeMapper.update(null, Wrappers.<ProductAttributePO>lambdaUpdate()
                .eq(ProductAttributePO::getId, id)
                .set(ProductAttributePO::getAttributeName, attributeName)
                .set(ProductAttributePO::getInputType, inputType)
                .set(ProductAttributePO::getOptionsJson, writeOptions(options))
                .set(ProductAttributePO::getRequired, required)
                .set(ProductAttributePO::getSearchable, searchable)
                .set(ProductAttributePO::getFilterable, filterable)
                .set(ProductAttributePO::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        attributeMapper.update(null, Wrappers.<ProductAttributePO>lambdaUpdate()
                .eq(ProductAttributePO::getId, id)
                .set(ProductAttributePO::getStatus, status)
                .set(ProductAttributePO::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public void softDelete(Long id) {
        attributeMapper.deleteById(id);
    }

    /** 店铺可用范围：平台属性 OR 本店铺属性。 */
    private LambdaQueryWrapper<ProductAttributePO> usableQuery(long tenantId, long shopId) {
        LambdaQueryWrapper<ProductAttributePO> query = Wrappers.lambdaQuery();
        applyUsable(query, tenantId, shopId);
        return query;
    }

    private void applyUsable(LambdaQueryWrapper<ProductAttributePO> query, long tenantId, long shopId) {
        query.and(w -> w.eq(ProductAttributePO::getAttributeScope, SCOPE_PLATFORM)
                .or(o -> o.eq(ProductAttributePO::getAttributeScope, SCOPE_SHOP)
                        .eq(ProductAttributePO::getTenantId, tenantId)
                        .eq(ProductAttributePO::getShopId, shopId)));
    }

    private LambdaQueryWrapper<ProductAttributePO> baseFilter(Integer status, Integer inputType, String keyword) {
        LambdaQueryWrapper<ProductAttributePO> query = Wrappers.lambdaQuery();
        if (status != null) {
            query.eq(ProductAttributePO::getStatus, status);
        }
        if (inputType != null) {
            query.eq(ProductAttributePO::getInputType, inputType);
        }
        if (keyword != null && !keyword.isBlank()) {
            String trimmed = keyword.trim();
            query.and(w -> w.like(ProductAttributePO::getAttributeName, trimmed)
                    .or()
                    .like(ProductAttributePO::getAttributeCode, trimmed));
        }
        return query;
    }

    private String writeOptions(List<AttributeOption> options) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(options);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("属性选项序列化失败", e);
        }
    }

    private List<AttributeOption> readOptions(String optionsJson) {
        if (optionsJson == null || optionsJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(optionsJson, OPTIONS_TYPE);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("属性选项解析失败", e);
        }
    }

    private Attribute toDomain(ProductAttributePO po) {
        if (po == null) {
            return null;
        }
        return Attribute.builder()
                .id(po.getId())
                .attributeScope(po.getAttributeScope())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .attributeCode(po.getAttributeCode())
                .attributeName(po.getAttributeName())
                .inputType(po.getInputType())
                .options(readOptions(po.getOptionsJson()))
                .required(po.getRequired())
                .searchable(po.getSearchable())
                .filterable(po.getFilterable())
                .status(po.getStatus())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
