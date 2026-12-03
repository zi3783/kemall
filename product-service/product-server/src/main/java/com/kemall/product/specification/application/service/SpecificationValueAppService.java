package com.kemall.product.specification.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.product.api.dto.specification.CreateSpecificationValueRequest;
import com.kemall.product.api.dto.specification.SortSpecificationItem;
import com.kemall.product.api.dto.specification.SortSpecificationsRequest;
import com.kemall.product.api.dto.specification.SpecificationValueInfo;
import com.kemall.product.api.dto.specification.UpdateSpecificationValueRequest;
import com.kemall.product.specification.application.support.SpecificationScopeFactory;
import com.kemall.product.specification.domain.exception.SpecificationBusinessException;
import com.kemall.product.specification.domain.exception.SpecificationErrorCode;
import com.kemall.product.specification.domain.model.Specification;
import com.kemall.product.specification.domain.model.SpecificationValue;
import com.kemall.product.specification.domain.repository.SkuSpecificationRepository;
import com.kemall.product.specification.domain.repository.SpecificationRepository;
import com.kemall.product.specification.domain.repository.SpecificationValueRepository;
import com.kemall.product.specification.infrastructure.persistence.mapper.SkuSpecReferenceMapper;
import com.kemall.product.sync.domain.repository.SyncVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 规格值应用服务。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpecificationValueAppService {

    private final SpecificationRepository specificationRepository;

    private final SpecificationValueRepository specificationValueRepository;

    private final SkuSpecificationRepository skuSpecificationRepository;

    private final SkuSpecReferenceMapper skuSpecReferenceMapper;

    private final SyncVersionRepository syncVersionRepository;

    public List<SpecificationValueInfo> list(SpecificationScopeFactory.ShopScope scope, Long spuId,
                                             Long specificationId) {
        validateSpu(scope, spuId);
        requireSpecification(scope, spuId, specificationId);
        return specificationValueRepository.findBySpecificationId(specificationId).stream()
                .map(this::toInfo)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public SpecificationValueInfo create(SpecificationScopeFactory.ShopScope scope, Long spuId,
                                         Long specificationId, CreateSpecificationValueRequest request) {
        validateSpu(scope, spuId);
        requireSpecification(scope, spuId, specificationId);
        if (specificationValueRepository.existsByCode(specificationId, request.getValueCode(), null)) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_VALUE_CODE_DUPLICATED,
                    Map.of("specificationId", specificationId, "valueCode", request.getValueCode()));
        }
        if (specificationValueRepository.existsByName(specificationId, request.getValueName(), null)) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_VALUE_NAME_DUPLICATED,
                    Map.of("specificationId", specificationId, "valueName", request.getValueName()));
        }
        int sortNo = request.getSortNo() == null
                ? (int) specificationValueRepository.countBySpecificationId(specificationId)
                : request.getSortNo();
        SpecificationValue value = SpecificationValue.builder()
                .id(IdWorker.getId())
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .spuId(spuId)
                .specificationId(specificationId)
                .valueCode(request.getValueCode())
                .valueName(request.getValueName())
                .sortNo(sortNo)
                .build();
        try {
            specificationValueRepository.insert(value);
        } catch (DuplicateKeyException e) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_VALUE_CODE_DUPLICATED,
                    Map.of("specificationId", specificationId, "valueCode", request.getValueCode()));
        }
        log.info("[SPEC-VALUE] 新增规格值 spuId={} specificationId={} valueId={}",
                spuId, specificationId, value.getId());
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        return toInfo(value);
    }

    @Transactional(rollbackFor = Exception.class)
    public SpecificationValueInfo update(SpecificationScopeFactory.ShopScope scope, Long spuId,
                                         Long specificationId, Long valueId,
                                         UpdateSpecificationValueRequest request) {
        validateSpu(scope, spuId);
        requireSpecification(scope, spuId, specificationId);
        SpecificationValue current = requireValue(scope, spuId, specificationId, valueId);
        if (specificationValueRepository.existsByName(specificationId, request.getValueName(), valueId)) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_VALUE_NAME_DUPLICATED,
                    Map.of("specificationId", specificationId, "valueName", request.getValueName()));
        }
        int sortNo = request.getSortNo() == null ? current.getSortNo() : request.getSortNo();
        specificationValueRepository.updateBasic(valueId, request.getValueName(), sortNo);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPEC-VALUE] 修改规格值 specificationId={} valueId={}", specificationId, valueId);
        return toInfo(requireValue(scope, spuId, specificationId, valueId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(SpecificationScopeFactory.ShopScope scope, Long spuId,
                       Long specificationId, Long valueId) {
        validateSpu(scope, spuId);
        requireSpecification(scope, spuId, specificationId);
        requireValue(scope, spuId, specificationId, valueId);
        if (skuSpecificationRepository.countBySpecificationValueId(valueId) > 0) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_VALUE_IN_USE_BY_SKU,
                    Map.of("specificationId", specificationId, "specificationValueId", valueId));
        }
        specificationValueRepository.deleteById(valueId);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPEC-VALUE] 删除规格值 specificationId={} valueId={}", specificationId, valueId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void sort(SpecificationScopeFactory.ShopScope scope, Long spuId,
                     Long specificationId, SortSpecificationsRequest request) {
        validateSpu(scope, spuId);
        requireSpecification(scope, spuId, specificationId);
        Set<Long> ids = new HashSet<>();
        for (SortSpecificationItem item : request.getItems()) {
            if (!ids.add(item.getId())) {
                throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_VALUE_REQUEST_INVALID,
                        Map.of("duplicatedId", item.getId()));
            }
        }
        Set<Long> owned = specificationValueRepository.findBySpecificationId(specificationId).stream()
                .map(SpecificationValue::getId)
                .collect(Collectors.toSet());
        for (Long id : ids) {
            if (!owned.contains(id)) {
                throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_VALUE_NOT_FOUND,
                        Map.of("specificationId", specificationId, "specificationValueId", id));
            }
        }
        for (SortSpecificationItem item : request.getItems()) {
            specificationValueRepository.updateSortNo(item.getId(), item.getSortNo());
        }
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPEC-VALUE] 规格值排序 specificationId={} size={}", specificationId, request.getItems().size());
    }

    private void validateSpu(SpecificationScopeFactory.ShopScope scope, Long spuId) {
        if (skuSpecReferenceMapper.countSpu(scope.tenantId(), scope.shopId(), spuId) == 0) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_SPU_NOT_FOUND,
                    Map.of("spuId", spuId));
        }
    }

    private Specification requireSpecification(SpecificationScopeFactory.ShopScope scope, Long spuId,
                                               Long specificationId) {
        return specificationRepository.findByIdInScope(scope.tenantId(), scope.shopId(), spuId, specificationId)
                .orElseThrow(() -> new SpecificationBusinessException(SpecificationErrorCode.SPEC_NOT_FOUND,
                        Map.of("spuId", spuId, "specificationId", specificationId)));
    }

    /** 规格值必须存在、属于当前商品，且归属指定规格。 */
    private SpecificationValue requireValue(SpecificationScopeFactory.ShopScope scope, Long spuId,
                                            Long specificationId, Long valueId) {
        SpecificationValue value = specificationValueRepository
                .findByIdInScope(scope.tenantId(), scope.shopId(), spuId, valueId)
                .orElseThrow(() -> new SpecificationBusinessException(SpecificationErrorCode.SPEC_VALUE_NOT_FOUND,
                        Map.of("spuId", spuId, "specificationValueId", valueId)));
        if (!specificationId.equals(value.getSpecificationId())) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_VALUE_MISMATCH,
                    Map.of("specificationId", specificationId, "specificationValueId", valueId));
        }
        return value;
    }

    private SpecificationValueInfo toInfo(SpecificationValue value) {
        return SpecificationValueInfo.builder()
                .id(value.getId())
                .specificationId(value.getSpecificationId())
                .valueCode(value.getValueCode())
                .valueName(value.getValueName())
                .sortNo(value.getSortNo())
                .createdAt(value.getCreatedAt())
                .build();
    }
}
