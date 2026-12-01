package com.kemall.product.attribute.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.product.api.dto.attribute.AttributeOption;
import com.kemall.product.api.dto.attribute.BindCategoryAttributeRequest;
import com.kemall.product.api.dto.attribute.CategoryAttributeInfo;
import com.kemall.product.api.dto.attribute.CategoryAttributeSortItem;
import com.kemall.product.api.dto.attribute.SortCategoryAttributeRequest;
import com.kemall.product.api.enums.AttributeStatus;
import com.kemall.product.api.enums.CategoryType;
import com.kemall.product.attribute.application.support.AttributeScopeFactory;
import com.kemall.product.attribute.domain.exception.AttributeBusinessException;
import com.kemall.product.attribute.domain.exception.AttributeErrorCode;
import com.kemall.product.attribute.domain.model.Attribute;
import com.kemall.product.attribute.domain.model.CategoryAttribute;
import com.kemall.product.attribute.domain.repository.AttributeRepository;
import com.kemall.product.attribute.domain.repository.CategoryAttributeRepository;
import com.kemall.product.category.domain.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 店铺分类属性模板应用服务。
 *
 * <p>分类必须是本店铺的商家分类（category_type=2）；
 * 可绑定属性 = 平台属性 ∪ 本店铺属性。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CategoryAttributeAppService {

    private final CategoryRepository categoryRepository;

    private final AttributeRepository attributeRepository;

    private final CategoryAttributeRepository categoryAttributeRepository;

    public List<CategoryAttributeInfo> list(AttributeScopeFactory.ShopScope scope, Long categoryId) {
        requireShopCategory(scope, categoryId);
        List<CategoryAttribute> links = categoryAttributeRepository.findByCategoryId(categoryId);
        if (links.isEmpty()) {
            return List.of();
        }
        Map<Long, Attribute> attributes = attributeRepository
                .findUsableByIds(scope.tenantId(), scope.shopId(),
                        links.stream().map(CategoryAttribute::getAttributeId).toList())
                .stream()
                .collect(Collectors.toMap(Attribute::getId, Function.identity()));
        return links.stream()
                .map(link -> {
                    Attribute attribute = attributes.get(link.getAttributeId());
                    return attribute == null ? null : toInfo(attribute, link.getSortNo());
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public CategoryAttributeInfo bind(AttributeScopeFactory.ShopScope scope, Long categoryId,
                                      BindCategoryAttributeRequest request) {
        requireShopCategory(scope, categoryId);
        Attribute attribute = attributeRepository
                .findUsable(scope.tenantId(), scope.shopId(), request.getAttributeId())
                .orElseThrow(() -> new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_NOT_USABLE,
                        Map.of("attributeId", request.getAttributeId())));
        if (attribute.getStatus() == null || attribute.getStatus() != AttributeStatus.ENABLED.getCode()) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_DISABLED,
                    Map.of("attributeId", request.getAttributeId()));
        }
        if (categoryAttributeRepository.findByCategoryIdAndAttributeId(categoryId, request.getAttributeId())
                .isPresent()) {
            throw new AttributeBusinessException(AttributeErrorCode.CATEGORY_ATTRIBUTE_DUPLICATED,
                    Map.of("categoryId", categoryId, "attributeId", request.getAttributeId()));
        }
        int sortNo = request.getSortNo() == null
                ? (int) categoryAttributeRepository.countByCategoryId(categoryId)
                : request.getSortNo();
        CategoryAttribute link = CategoryAttribute.builder()
                .id(IdWorker.getId())
                .categoryId(categoryId)
                .attributeId(request.getAttributeId())
                .sortNo(sortNo)
                .build();
        categoryAttributeRepository.insert(link);
        log.info("[CATEGORY-ATTRIBUTE] 店铺分类绑定属性 tenantId={} shopId={} categoryId={} attributeId={} sortNo={}",
                scope.tenantId(), scope.shopId(), categoryId, request.getAttributeId(), sortNo);
        return toInfo(attribute, sortNo);
    }

    @Transactional(rollbackFor = Exception.class)
    public void unbind(AttributeScopeFactory.ShopScope scope, Long categoryId, Long attributeId) {
        requireShopCategory(scope, categoryId);
        CategoryAttribute link = categoryAttributeRepository
                .findByCategoryIdAndAttributeId(categoryId, attributeId)
                .orElseThrow(() -> new AttributeBusinessException(AttributeErrorCode.CATEGORY_ATTRIBUTE_NOT_FOUND,
                        Map.of("categoryId", categoryId, "attributeId", attributeId)));
        Optional<Attribute> attribute = attributeRepository
                .findUsable(scope.tenantId(), scope.shopId(), attributeId);
        if (attribute.isPresent() && attribute.get().getRequired() != null
                && attribute.get().getRequired() == 1) {
            throw new AttributeBusinessException(
                    AttributeErrorCode.CATEGORY_ATTRIBUTE_REQUIRED_REMOVE_FORBIDDEN,
                    Map.of("categoryId", categoryId, "attributeId", attributeId));
        }
        categoryAttributeRepository.deleteById(link.getId());
        log.info("[CATEGORY-ATTRIBUTE] 店铺分类解绑属性 categoryId={} attributeId={}", categoryId, attributeId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void sort(AttributeScopeFactory.ShopScope scope, Long categoryId,
                     SortCategoryAttributeRequest request) {
        requireShopCategory(scope, categoryId);
        Set<Long> attributeIds = new HashSet<>();
        for (CategoryAttributeSortItem item : request.getItems()) {
            if (!attributeIds.add(item.getAttributeId())) {
                throw new AttributeBusinessException(AttributeErrorCode.CATEGORY_ATTRIBUTE_REQUEST_INVALID,
                        Map.of("duplicatedAttributeId", item.getAttributeId()));
            }
        }
        Set<Long> bound = categoryAttributeRepository.findByCategoryId(categoryId).stream()
                .map(CategoryAttribute::getAttributeId)
                .collect(Collectors.toSet());
        for (Long attributeId : attributeIds) {
            if (!bound.contains(attributeId)) {
                throw new AttributeBusinessException(AttributeErrorCode.CATEGORY_ATTRIBUTE_NOT_FOUND,
                        Map.of("categoryId", categoryId, "attributeId", attributeId));
            }
        }
        for (CategoryAttributeSortItem item : request.getItems()) {
            categoryAttributeRepository.updateSortNo(categoryId, item.getAttributeId(), item.getSortNo());
        }
        log.info("[CATEGORY-ATTRIBUTE] 店铺分类属性排序 categoryId={} size={}", categoryId, request.getItems().size());
    }

    /** 校验分类存在、为本店铺的商家分类。 */
    private void requireShopCategory(AttributeScopeFactory.ShopScope scope, Long categoryId) {
        boolean exists = categoryRepository.findByIdInScope(
                categoryId, CategoryType.SHOP.getCode(), scope.tenantId(), scope.shopId()).isPresent();
        if (!exists) {
            throw new AttributeBusinessException(AttributeErrorCode.CATEGORY_ATTRIBUTE_CATEGORY_NOT_FOUND,
                    Map.of("categoryId", categoryId));
        }
    }

    private CategoryAttributeInfo toInfo(Attribute attribute, Integer sortNo) {
        return CategoryAttributeInfo.builder()
                .attributeId(attribute.getId())
                .attributeScope(attribute.getAttributeScope())
                .attributeCode(attribute.getAttributeCode())
                .attributeName(attribute.getAttributeName())
                .inputType(attribute.getInputType())
                .options(attribute.getOptions() == null ? List.<AttributeOption>of() : attribute.getOptions())
                .required(attribute.getRequired())
                .searchable(attribute.getSearchable())
                .filterable(attribute.getFilterable())
                .status(attribute.getStatus())
                .sortNo(sortNo)
                .build();
    }
}
