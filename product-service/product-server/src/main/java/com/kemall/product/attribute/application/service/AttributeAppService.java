package com.kemall.product.attribute.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.product.api.dto.attribute.AttributeInfo;
import com.kemall.product.api.dto.attribute.AttributeOption;
import com.kemall.product.api.dto.attribute.CreateAttributeRequest;
import com.kemall.product.api.dto.attribute.UpdateAttributeRequest;
import com.kemall.product.api.enums.AttributeInputType;
import com.kemall.product.api.enums.AttributeStatus;
import com.kemall.product.attribute.application.support.AttributeScopeFactory;
import com.kemall.product.attribute.domain.exception.AttributeBusinessException;
import com.kemall.product.attribute.domain.exception.AttributeErrorCode;
import com.kemall.product.attribute.domain.model.Attribute;
import com.kemall.product.attribute.domain.repository.AttributeRepository;
import com.kemall.product.attribute.infrastructure.persistence.mapper.SpuAttributeReferenceMapper;
import com.kemall.product.sync.domain.repository.SyncVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 属性定义应用服务。
 *
 * <p>管理操作（增删改/启停）按 scope 精确隔离；
 * 店铺可用查询返回平台属性 ∪ 本店铺属性。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AttributeAppService {

    private final AttributeRepository attributeRepository;

    private final SpuAttributeReferenceMapper spuAttributeReferenceMapper;

    private final SyncVersionRepository syncVersionRepository;

    /** 管理列表（精确作用域）。 */
    public PageResult<AttributeInfo> page(AttributeScopeFactory.ManagementScope scope,
                                          Integer status, Integer inputType, String keyword,
                                          int page, int size) {
        validateStatus(status);
        validateInputType(inputType);
        PageQuery query = PageQuery.of(page, size);
        List<AttributeInfo> records = attributeRepository
                .findPage(scope.scope(), scope.tenantId(), scope.shopId(),
                        status, inputType, keyword, query.offset(), (int) query.size())
                .stream()
                .map(this::toInfo)
                .toList();
        long total = attributeRepository.count(scope.scope(), scope.tenantId(), scope.shopId(),
                status, inputType, keyword);
        return PageResult.of(records, total, query.page(), query.size());
    }

    /** 店铺可用属性列表（平台 ∪ 本店铺，平台属性只读）。 */
    public PageResult<AttributeInfo> usablePage(AttributeScopeFactory.ShopScope scope,
                                                Integer status, Integer inputType, String keyword,
                                                int page, int size) {
        validateStatus(status);
        validateInputType(inputType);
        PageQuery query = PageQuery.of(page, size);
        List<AttributeInfo> records = attributeRepository
                .findUsablePage(scope.tenantId(), scope.shopId(),
                        status, inputType, keyword, query.offset(), (int) query.size())
                .stream()
                .map(this::toInfo)
                .toList();
        long total = attributeRepository.countUsable(scope.tenantId(), scope.shopId(),
                status, inputType, keyword);
        return PageResult.of(records, total, query.page(), query.size());
    }

    /** 管理详情（精确作用域）。 */
    public AttributeInfo get(AttributeScopeFactory.ManagementScope scope, Long attributeId) {
        return toInfo(requireInScope(scope, attributeId));
    }

    /** 店铺可用详情。 */
    public AttributeInfo usableGet(AttributeScopeFactory.ShopScope scope, Long attributeId) {
        return attributeRepository.findUsable(scope.tenantId(), scope.shopId(), attributeId)
                .map(this::toInfo)
                .orElseThrow(() -> new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_NOT_FOUND,
                        Map.of("attributeId", attributeId)));
    }

    @Transactional(rollbackFor = Exception.class)
    public AttributeInfo create(AttributeScopeFactory.ManagementScope scope, CreateAttributeRequest request) {
        int status = request.getStatus() == null ? AttributeStatus.ENABLED.getCode() : request.getStatus();
        validateStatus(status);
        List<AttributeOption> options = normalizeOptions(request.getInputType(), request.getOptions());
        if (attributeRepository.existsByCode(scope.scope(), scope.tenantId(), scope.shopId(),
                request.getAttributeCode(), null)) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_CODE_DUPLICATED,
                    Map.of("attributeCode", request.getAttributeCode()));
        }
        Attribute attribute = Attribute.builder()
                .id(IdWorker.getId())
                .attributeScope(scope.scope())
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .attributeCode(request.getAttributeCode())
                .attributeName(request.getAttributeName())
                .inputType(request.getInputType())
                .options(options)
                .required(flag(request.getRequired()))
                .searchable(flag(request.getSearchable()))
                .filterable(flag(request.getFilterable()))
                .status(status)
                .build();
        try {
            attributeRepository.insert(attribute);
        } catch (DuplicateKeyException e) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_CODE_DUPLICATED,
                    Map.of("attributeCode", request.getAttributeCode()));
        }
        log.info("[ATTRIBUTE] 新增属性 attributeId={} scope={} tenantId={} shopId={} code={}",
                attribute.getId(), scope.scope(), scope.tenantId(), scope.shopId(), attribute.getAttributeCode());
        return toInfo(attribute);
    }

    @Transactional(rollbackFor = Exception.class)
    public AttributeInfo update(AttributeScopeFactory.ManagementScope scope, Long attributeId,
                                UpdateAttributeRequest request) {
        Attribute current = requireInScope(scope, attributeId);
        Integer inputType = request.getInputType() == null ? current.getInputType() : request.getInputType();
        List<AttributeOption> options;
        if (request.getOptions() != null) {
            options = normalizeOptions(inputType, request.getOptions());
        } else if (!Objects.equals(inputType, current.getInputType())) {
            options = normalizeOptions(inputType, List.of());
        } else {
            options = normalizeOptions(inputType, current.getOptions());
        }
        attributeRepository.updateBasic(attributeId, request.getAttributeName(), inputType, options,
                request.getRequired() == null ? current.getRequired() : flag(request.getRequired()),
                request.getSearchable() == null ? current.getSearchable() : flag(request.getSearchable()),
                request.getFilterable() == null ? current.getFilterable() : flag(request.getFilterable()));
        log.info("[ATTRIBUTE] 修改属性 attributeId={} scope={} inputType={}", attributeId, scope.scope(), inputType);
        syncVersionRepository.bumpByAttribute(attributeId);
        return toInfo(requireInScope(scope, attributeId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(AttributeScopeFactory.ManagementScope scope, Long attributeId) {
        requireInScope(scope, attributeId);
        if (spuAttributeReferenceMapper.countCategoryLinks(attributeId) > 0
                || spuAttributeReferenceMapper.countAttributeValues(attributeId) > 0) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_IN_USE,
                    Map.of("attributeId", attributeId));
        }
        attributeRepository.softDelete(attributeId);
        log.info("[ATTRIBUTE] 删除属性 attributeId={} scope={}", attributeId, scope.scope());
    }

    public void changeStatus(AttributeScopeFactory.ManagementScope scope, Long attributeId, Integer status) {
        validateStatus(status);
        requireInScope(scope, attributeId);
        attributeRepository.updateStatus(attributeId, status);
        log.info("[ATTRIBUTE] 属性状态变更 attributeId={} scope={} status={}", attributeId, scope.scope(), status);
    }

    private Attribute requireInScope(AttributeScopeFactory.ManagementScope scope, Long attributeId) {
        return attributeRepository.findByScope(scope.scope(), scope.tenantId(), scope.shopId(), attributeId)
                .orElseThrow(() -> new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_NOT_FOUND,
                        Map.of("attributeId", attributeId)));
    }

    private List<AttributeOption> normalizeOptions(Integer inputType, List<AttributeOption> options) {
        AttributeInputType type = AttributeInputType.fromCode(inputType);
        if (type == null) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_REQUEST_INVALID,
                    Map.of("inputType", String.valueOf(inputType)));
        }
        if (type.requiresOptions()) {
            if (options == null || options.isEmpty()) {
                throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_OPTIONS_INVALID,
                        Map.of("inputType", inputType, "reason", "选项不能为空"));
            }
            Set<String> seen = new HashSet<>();
            List<AttributeOption> normalized = new ArrayList<>(options.size());
            for (AttributeOption option : options) {
                String value = option.getValue() == null ? "" : option.getValue().trim();
                if (value.isEmpty()) {
                    throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_OPTIONS_INVALID,
                            Map.of("reason", "选项值不能为空"));
                }
                if (!seen.add(value)) {
                    throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_OPTIONS_INVALID,
                            Map.of("reason", "选项值重复", "value", value));
                }
                String label = option.getLabel() == null || option.getLabel().isBlank()
                        ? value : option.getLabel().trim();
                normalized.add(new AttributeOption(value, label));
            }
            return normalized;
        }
        if (options != null && !options.isEmpty()) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_OPTIONS_INVALID,
                    Map.of("inputType", inputType, "reason", "非单选/多选属性不允许配置选项"));
        }
        return List.of();
    }

    private void validateInputType(Integer inputType) {
        if (inputType != null && AttributeInputType.fromCode(inputType) == null) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_REQUEST_INVALID,
                    Map.of("inputType", inputType));
        }
    }

    private void validateStatus(Integer status) {
        if (status != null && AttributeStatus.fromCode(status) == null) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_REQUEST_INVALID,
                    Map.of("status", String.valueOf(status)));
        }
    }

    private Integer flag(Integer value) {
        if (value == null) {
            return 0;
        }
        if (value != 0 && value != 1) {
            throw new AttributeBusinessException(AttributeErrorCode.ATTRIBUTE_REQUEST_INVALID,
                    Map.of("flag", String.valueOf(value)));
        }
        return value;
    }

    private AttributeInfo toInfo(Attribute attribute) {
        return AttributeInfo.builder()
                .id(attribute.getId())
                .attributeScope(attribute.getAttributeScope())
                .tenantId(attribute.getTenantId())
                .shopId(attribute.getShopId())
                .attributeCode(attribute.getAttributeCode())
                .attributeName(attribute.getAttributeName())
                .inputType(attribute.getInputType())
                .options(attribute.getOptions())
                .required(attribute.getRequired())
                .searchable(attribute.getSearchable())
                .filterable(attribute.getFilterable())
                .status(attribute.getStatus())
                .createdAt(attribute.getCreatedAt())
                .updatedAt(attribute.getUpdatedAt())
                .build();
    }
}
