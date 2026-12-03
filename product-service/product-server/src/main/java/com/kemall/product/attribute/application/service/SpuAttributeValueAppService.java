package com.kemall.product.attribute.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.product.api.dto.attribute.SaveSpuAttributeValuesRequest;
import com.kemall.product.api.dto.attribute.SpuAttributeValueInfo;
import com.kemall.product.api.dto.attribute.SpuAttributeValueItem;
import com.kemall.product.attribute.application.support.AttributeScopeFactory;
import com.kemall.product.attribute.application.support.AttributeValueValidator;
import com.kemall.product.attribute.domain.exception.AttributeBusinessException;
import com.kemall.product.attribute.domain.exception.AttributeErrorCode;
import com.kemall.product.attribute.domain.model.Attribute;
import com.kemall.product.attribute.domain.model.CategoryAttribute;
import com.kemall.product.attribute.domain.model.SpuAttributeValue;
import com.kemall.product.attribute.domain.repository.AttributeRepository;
import com.kemall.product.attribute.domain.repository.CategoryAttributeRepository;
import com.kemall.product.attribute.domain.repository.SpuAttributeValueRepository;
import com.kemall.product.attribute.infrastructure.persistence.mapper.SpuAttributeReferenceMapper;
import com.kemall.product.sync.domain.repository.SyncVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * SPU 属性值应用服务（店铺空间）。
 *
 * <p>店铺可填属性 = 平台属性 ∪ 本店铺属性；
 * 必填完整性基于 SPU 绑定的店铺分类属性模板。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpuAttributeValueAppService {

    private final AttributeRepository attributeRepository;

    private final SpuAttributeValueRepository spuAttributeValueRepository;

    private final CategoryAttributeRepository categoryAttributeRepository;

    private final SpuAttributeReferenceMapper spuAttributeReferenceMapper;

    private final AttributeValueValidator valueValidator;

    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    private final SyncVersionRepository syncVersionRepository;

    public List<SpuAttributeValueInfo> list(AttributeScopeFactory.ShopScope scope, Long spuId) {
        validateSpu(scope, spuId);
        List<SpuAttributeValue> values = spuAttributeValueRepository
                .findBySpuId(scope.tenantId(), scope.shopId(), spuId);
        if (values.isEmpty()) {
            return List.of();
        }
        Map<Long, Attribute> attributes = attributeRepository
                .findUsableByIds(scope.tenantId(), scope.shopId(),
                        values.stream().map(SpuAttributeValue::getAttributeId).toList())
                .stream()
                .collect(Collectors.toMap(Attribute::getId, Function.identity()));
        return values.stream()
                .map(value -> {
                    Attribute attribute = attributes.get(value.getAttributeId());
                    return attribute == null ? null : toInfo(attribute, value);
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public SpuAttributeValueInfo create(AttributeScopeFactory.ShopScope scope, Long spuId,
                                        SpuAttributeValueItem item) {
        validateSpu(scope, spuId);
        Attribute attribute = requireUsableEnabledAttribute(scope, item.getAttributeId());
        assertCoreAttributeMutable(scope, spuId, attribute);
        String valueJson = valueValidator.validateAndSerialize(attribute, item.getValue());
        if (spuAttributeValueRepository.findBySpuIdAndAttributeId(
                scope.tenantId(), scope.shopId(), spuId, attribute.getId()).isPresent()) {
            throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_DUPLICATED,
                    Map.of("spuId", spuId, "attributeId", attribute.getId()));
        }
        SpuAttributeValue value = SpuAttributeValue.builder()
                .id(IdWorker.getId())
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .spuId(spuId)
                .attributeId(attribute.getId())
                .valueJson(valueJson)
                .build();
        spuAttributeValueRepository.insert(value);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPU-ATTRIBUTE] 新增属性值 tenantId={} shopId={} spuId={} attributeId={}",
                scope.tenantId(), scope.shopId(), spuId, attribute.getId());
        return toInfo(attribute, value);
    }

    @Transactional(rollbackFor = Exception.class)
    public SpuAttributeValueInfo update(AttributeScopeFactory.ShopScope scope, Long spuId,
                                        Long attributeId, Object value) {
        validateSpu(scope, spuId);
        Attribute attribute = requireUsableEnabledAttribute(scope, attributeId);
        assertCoreAttributeMutable(scope, spuId, attribute);
        SpuAttributeValue existing = spuAttributeValueRepository
                .findBySpuIdAndAttributeId(scope.tenantId(), scope.shopId(), spuId, attributeId)
                .orElseThrow(() -> new AttributeBusinessException(
                        AttributeErrorCode.SPU_ATTRIBUTE_VALUE_NOT_FOUND,
                        Map.of("spuId", spuId, "attributeId", attributeId)));
        String valueJson = valueValidator.validateAndSerialize(attribute, value);
        spuAttributeValueRepository.updateValue(existing.getId(), valueJson);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPU-ATTRIBUTE] 修改属性值 spuId={} attributeId={}", spuId, attributeId);
        return SpuAttributeValueInfo.builder()
                .attributeId(attribute.getId())
                .attributeScope(attribute.getAttributeScope())
                .attributeCode(attribute.getAttributeCode())
                .attributeName(attribute.getAttributeName())
                .inputType(attribute.getInputType())
                .value(valueValidator.parse(valueJson))
                .updatedAt(existing.getUpdatedAt())
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(AttributeScopeFactory.ShopScope scope, Long spuId, Long attributeId) {
        validateSpu(scope, spuId);
        SpuAttributeValue existing = spuAttributeValueRepository
                .findBySpuIdAndAttributeId(scope.tenantId(), scope.shopId(), spuId, attributeId)
                .orElseThrow(() -> new AttributeBusinessException(
                        AttributeErrorCode.SPU_ATTRIBUTE_VALUE_NOT_FOUND,
                        Map.of("spuId", spuId, "attributeId", attributeId)));
        attributeRepository.findUsable(scope.tenantId(), scope.shopId(), attributeId).ifPresent(attribute -> {
            if (attribute.getRequired() != null && attribute.getRequired() == 1) {
                throw new AttributeBusinessException(
                        AttributeErrorCode.SPU_ATTRIBUTE_VALUE_REQUIRED_DELETE_FORBIDDEN,
                        Map.of("spuId", spuId, "attributeId", attributeId));
            }
        });
        spuAttributeValueRepository.deleteById(existing.getId());
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPU-ATTRIBUTE] 删除属性值 spuId={} attributeId={}", spuId, attributeId);
    }

    /**
     * 批量保存：整体覆盖该 SPU 的属性值，并校验店铺分类模板上的必填属性完整性。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<SpuAttributeValueInfo> batchSave(AttributeScopeFactory.ShopScope scope, Long spuId,
                                                 SaveSpuAttributeValuesRequest request) {
        validateSpu(scope, spuId);
        Set<Long> attributeIds = new HashSet<>();
        for (SpuAttributeValueItem item : request.getItems()) {
            if (!attributeIds.add(item.getAttributeId())) {
                throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_DUPLICATED,
                        Map.of("spuId", spuId, "attributeId", item.getAttributeId()));
            }
        }
        Map<Long, Attribute> attributes = attributeRepository
                .findUsableByIds(scope.tenantId(), scope.shopId(), attributeIds)
                .stream()
                .collect(Collectors.toMap(Attribute::getId, Function.identity()));
        Map<Long, String> valuesJson = new HashMap<>();
        for (SpuAttributeValueItem item : request.getItems()) {
            Attribute attribute = attributes.get(item.getAttributeId());
            if (attribute == null) {
                throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_NOT_USABLE,
                        Map.of("attributeId", item.getAttributeId()));
            }
            if (attribute.getStatus() == null || attribute.getStatus() != 1) {
                throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_DISABLED,
                        Map.of("attributeId", item.getAttributeId()));
            }
            valuesJson.put(attribute.getId(), valueValidator.validateAndSerialize(attribute, item.getValue()));
        }
        validateRequiredAttributes(scope, spuId, attributeIds);

        List<SpuAttributeValue> existing = spuAttributeValueRepository
                .findBySpuId(scope.tenantId(), scope.shopId(), spuId);
        Map<Long, SpuAttributeValue> existingByAttribute = existing.stream()
                .collect(Collectors.toMap(SpuAttributeValue::getAttributeId, Function.identity()));

        // 上架后限制：必填（核心）属性的取值必须保持不变，仅允许调整非必填属性
        if (isOnShelf(scope, spuId)) {
            for (Attribute attribute : attributes.values()) {
                if (!isRequired(attribute)) {
                    continue;
                }
                SpuAttributeValue current = existingByAttribute.get(attribute.getId());
                if (current == null || !jsonEquals(current.getValueJson(), valuesJson.get(attribute.getId()))) {
                    throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_LOCKED_ON_SHELF,
                            Map.of("spuId", spuId, "attributeId", attribute.getId(),
                                    "attributeCode", attribute.getAttributeCode()));
                }
            }
        }

        List<Long> toDelete = existing.stream()
                .filter(value -> !attributeIds.contains(value.getAttributeId()))
                .map(SpuAttributeValue::getId)
                .toList();
        spuAttributeValueRepository.deleteByIds(toDelete);

        List<SpuAttributeValueInfo> result = new ArrayList<>(request.getItems().size());
        for (SpuAttributeValueItem item : request.getItems()) {
            Attribute attribute = attributes.get(item.getAttributeId());
            String valueJson = valuesJson.get(attribute.getId());
            SpuAttributeValue current = existingByAttribute.get(attribute.getId());
            if (current != null) {
                spuAttributeValueRepository.updateValue(current.getId(), valueJson);
            } else {
                SpuAttributeValue created = SpuAttributeValue.builder()
                        .id(IdWorker.getId())
                        .tenantId(scope.tenantId())
                        .shopId(scope.shopId())
                        .spuId(spuId)
                        .attributeId(attribute.getId())
                        .valueJson(valueJson)
                        .build();
                spuAttributeValueRepository.insert(created);
            }
            result.add(SpuAttributeValueInfo.builder()
                    .attributeId(attribute.getId())
                    .attributeScope(attribute.getAttributeScope())
                    .attributeCode(attribute.getAttributeCode())
                    .attributeName(attribute.getAttributeName())
                    .inputType(attribute.getInputType())
                    .value(valueValidator.parse(valueJson))
                    .build());
        }
        log.info("[SPU-ATTRIBUTE] 批量保存 spuId={} size={} deleted={}",
                spuId, request.getItems().size(), toDelete.size());
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        return result;
    }

    /** 必填完整性：SPU 绑定的店铺分类模板上，启用且必填的属性必须全部填写。 */
    private void validateRequiredAttributes(AttributeScopeFactory.ShopScope scope, Long spuId,
                                            Set<Long> providedAttributeIds) {
        List<Long> shopCategoryIds = spuAttributeReferenceMapper
                .findShopCategoryIds(scope.tenantId(), scope.shopId(), spuId);
        if (shopCategoryIds.isEmpty()) {
            return;
        }
        Set<Long> linkedAttributeIds = categoryAttributeRepository.findByCategoryIds(shopCategoryIds)
                .stream()
                .map(CategoryAttribute::getAttributeId)
                .collect(Collectors.toSet());
        if (linkedAttributeIds.isEmpty()) {
            return;
        }
        for (Attribute attribute : attributeRepository
                .findUsableByIds(scope.tenantId(), scope.shopId(), linkedAttributeIds)) {
            boolean required = attribute.getRequired() != null && attribute.getRequired() == 1;
            boolean enabled = attribute.getStatus() != null && attribute.getStatus() == 1;
            if (required && enabled && !providedAttributeIds.contains(attribute.getId())) {
                throw new AttributeBusinessException(
                        AttributeErrorCode.SPU_ATTRIBUTE_VALUE_REQUIRED_MISSING,
                        Map.of("spuId", spuId, "attributeId", attribute.getId(),
                                "attributeCode", attribute.getAttributeCode()));
            }
        }
    }

    private void validateSpu(AttributeScopeFactory.ShopScope scope, Long spuId) {
        if (spuAttributeReferenceMapper.countSpu(scope.tenantId(), scope.shopId(), spuId) == 0) {
            throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_SPU_NOT_FOUND,
                    Map.of("spuId", spuId));
        }
    }

    /** 属性必须可用（平台 ∪ 本店铺）且启用。 */
    private Attribute requireUsableEnabledAttribute(AttributeScopeFactory.ShopScope scope, Long attributeId) {
        Attribute attribute = attributeRepository
                .findUsable(scope.tenantId(), scope.shopId(), attributeId)
                .orElseThrow(() -> new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_NOT_USABLE,
                        Map.of("attributeId", attributeId)));
        if (attribute.getStatus() == null || attribute.getStatus() != 1) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_DISABLED,
                    Map.of("attributeId", attributeId));
        }
        return attribute;
    }

    /** 上架后限制：必填（核心）属性不允许新增或修改取值。 */
    private void assertCoreAttributeMutable(AttributeScopeFactory.ShopScope scope, Long spuId, Attribute attribute) {
        if (isRequired(attribute) && isOnShelf(scope, spuId)) {
            throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_LOCKED_ON_SHELF,
                    Map.of("spuId", spuId, "attributeId", attribute.getId(),
                            "attributeCode", attribute.getAttributeCode()));
        }
    }

    private boolean isOnShelf(AttributeScopeFactory.ShopScope scope, Long spuId) {
        Integer status = spuAttributeReferenceMapper.selectSpuStatus(scope.tenantId(), scope.shopId(), spuId);
        return status != null && status == 1;
    }

    private boolean isRequired(Attribute attribute) {
        return attribute.getRequired() != null && attribute.getRequired() == 1;
    }

    /** JSON 语义比较（忽略空白与键序），避免 MySQL JSON 规范化导致误判。 */
    private boolean jsonEquals(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        try {
            return objectMapper.readTree(left).equals(objectMapper.readTree(right));
        } catch (Exception e) {
            return left.trim().equals(right.trim());
        }
    }

    private SpuAttributeValueInfo toInfo(Attribute attribute, SpuAttributeValue value) {
        return SpuAttributeValueInfo.builder()
                .attributeId(attribute.getId())
                .attributeScope(attribute.getAttributeScope())
                .attributeCode(attribute.getAttributeCode())
                .attributeName(attribute.getAttributeName())
                .inputType(attribute.getInputType())
                .value(valueValidator.parse(value.getValueJson()))
                .updatedAt(value.getUpdatedAt())
                .build();
    }
}
