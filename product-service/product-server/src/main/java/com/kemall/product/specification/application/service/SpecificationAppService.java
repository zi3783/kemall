package com.kemall.product.specification.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.product.api.dto.specification.CreateSpecificationRequest;
import com.kemall.product.api.dto.specification.SortSpecificationItem;
import com.kemall.product.api.dto.specification.SortSpecificationsRequest;
import com.kemall.product.api.dto.specification.SpecificationInfo;
import com.kemall.product.api.dto.specification.SpecificationValueInfo;
import com.kemall.product.api.dto.specification.UpdateSpecificationRequest;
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
 * 规格维度应用服务（SPU 级销售规格轴）。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpecificationAppService {

    private final SpecificationRepository specificationRepository;

    private final SpecificationValueRepository specificationValueRepository;

    private final SkuSpecificationRepository skuSpecificationRepository;

    private final SkuSpecReferenceMapper skuSpecReferenceMapper;

    private final SyncVersionRepository syncVersionRepository;

    public List<SpecificationInfo> list(SpecificationScopeFactory.ShopScope scope, Long spuId) {
        validateSpu(scope, spuId);
        List<Specification> specifications = specificationRepository.findBySpuId(
                scope.tenantId(), scope.shopId(), spuId);
        if (specifications.isEmpty()) {
            return List.of();
        }
        Map<Long, List<SpecificationValue>> valuesBySpecification = specificationValueRepository
                .findBySpecificationIds(specifications.stream().map(Specification::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(SpecificationValue::getSpecificationId));
        return specifications.stream()
                .map(specification -> toInfo(specification,
                        valuesBySpecification.getOrDefault(specification.getId(), List.of())))
                .toList();
    }

    public SpecificationInfo get(SpecificationScopeFactory.ShopScope scope, Long spuId, Long specificationId) {
        validateSpu(scope, spuId);
        Specification specification = requireSpecification(scope, spuId, specificationId);
        return toInfo(specification, specificationValueRepository.findBySpecificationId(specificationId));
    }

    @Transactional(rollbackFor = Exception.class)
    public SpecificationInfo create(SpecificationScopeFactory.ShopScope scope, Long spuId,
                                    CreateSpecificationRequest request) {
        validateSpu(scope, spuId);
        assertSpecMutable(scope, spuId);
        if (specificationRepository.existsByCode(scope.tenantId(), scope.shopId(), spuId,
                request.getSpecCode(), null)) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_CODE_DUPLICATED,
                    Map.of("spuId", spuId, "specCode", request.getSpecCode()));
        }
        if (specificationRepository.existsByName(scope.tenantId(), scope.shopId(), spuId,
                request.getSpecName(), null)) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_NAME_DUPLICATED,
                    Map.of("spuId", spuId, "specName", request.getSpecName()));
        }
        int sortNo = request.getSortNo() == null
                ? specificationRepository.findBySpuId(scope.tenantId(), scope.shopId(), spuId).size()
                : request.getSortNo();
        Specification specification = Specification.builder()
                .id(IdWorker.getId())
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .spuId(spuId)
                .specCode(request.getSpecCode())
                .specName(request.getSpecName())
                .sortNo(sortNo)
                .build();
        try {
            specificationRepository.insert(specification);
        } catch (DuplicateKeyException e) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_CODE_DUPLICATED,
                    Map.of("spuId", spuId, "specCode", request.getSpecCode()));
        }
        log.info("[SPEC] 新增规格 spuId={} specificationId={} code={}",
                spuId, specification.getId(), specification.getSpecCode());
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        return toInfo(specification, List.of());
    }

    @Transactional(rollbackFor = Exception.class)
    public SpecificationInfo update(SpecificationScopeFactory.ShopScope scope, Long spuId,
                                    Long specificationId, UpdateSpecificationRequest request) {
        validateSpu(scope, spuId);
        Specification current = requireSpecification(scope, spuId, specificationId);
        if (specificationRepository.existsByName(scope.tenantId(), scope.shopId(), spuId,
                request.getSpecName(), specificationId)) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_NAME_DUPLICATED,
                    Map.of("spuId", spuId, "specName", request.getSpecName()));
        }
        int sortNo = request.getSortNo() == null ? current.getSortNo() : request.getSortNo();
        specificationRepository.updateBasic(specificationId, request.getSpecName(), sortNo);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPEC] 修改规格 spuId={} specificationId={}", spuId, specificationId);
        return toInfo(requireSpecification(scope, spuId, specificationId),
                specificationValueRepository.findBySpecificationId(specificationId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(SpecificationScopeFactory.ShopScope scope, Long spuId, Long specificationId) {
        validateSpu(scope, spuId);
        assertSpecMutable(scope, spuId);
        requireSpecification(scope, spuId, specificationId);
        if (skuSpecificationRepository.countBySpecificationId(specificationId) > 0) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_IN_USE_BY_SKU,
                    Map.of("spuId", spuId, "specificationId", specificationId));
        }
        specificationValueRepository.deleteBySpecificationId(specificationId);
        specificationRepository.deleteById(specificationId);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPEC] 删除规格 spuId={} specificationId={}", spuId, specificationId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void sort(SpecificationScopeFactory.ShopScope scope, Long spuId, SortSpecificationsRequest request) {
        validateSpu(scope, spuId);
        Set<Long> ids = new HashSet<>();
        for (SortSpecificationItem item : request.getItems()) {
            if (!ids.add(item.getId())) {
                throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_REQUEST_INVALID,
                        Map.of("duplicatedId", item.getId()));
            }
        }
        Set<Long> owned = specificationRepository.findBySpuId(scope.tenantId(), scope.shopId(), spuId).stream()
                .map(Specification::getId)
                .collect(Collectors.toSet());
        for (Long id : ids) {
            if (!owned.contains(id)) {
                throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_NOT_FOUND,
                        Map.of("specificationId", id));
            }
        }
        for (SortSpecificationItem item : request.getItems()) {
            specificationRepository.updateSortNo(item.getId(), item.getSortNo());
        }
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SPEC] 规格排序 spuId={} size={}", spuId, request.getItems().size());
    }

    public void validateSpu(SpecificationScopeFactory.ShopScope scope, Long spuId) {
        if (skuSpecReferenceMapper.countSpu(scope.tenantId(), scope.shopId(), spuId) == 0) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_SPU_NOT_FOUND,
                    Map.of("spuId", spuId));
        }
    }

    /** 上架后限制：禁止增删规格维度（规格值与 SKU 组合会随之变化）。 */
    private void assertSpecMutable(SpecificationScopeFactory.ShopScope scope, Long spuId) {
        Integer status = skuSpecReferenceMapper.selectSpuStatus(scope.tenantId(), scope.shopId(), spuId);
        if (status != null && status == 1) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_LOCKED_ON_SHELF,
                    Map.of("spuId", spuId));
        }
    }

    private Specification requireSpecification(SpecificationScopeFactory.ShopScope scope, Long spuId,
                                               Long specificationId) {
        return specificationRepository.findByIdInScope(scope.tenantId(), scope.shopId(), spuId, specificationId)
                .orElseThrow(() -> new SpecificationBusinessException(SpecificationErrorCode.SPEC_NOT_FOUND,
                        Map.of("spuId", spuId, "specificationId", specificationId)));
    }

    private SpecificationInfo toInfo(Specification specification, List<SpecificationValue> values) {
        List<SpecificationValueInfo> valueInfos = values.stream()
                .map(value -> SpecificationValueInfo.builder()
                        .id(value.getId())
                        .specificationId(value.getSpecificationId())
                        .valueCode(value.getValueCode())
                        .valueName(value.getValueName())
                        .sortNo(value.getSortNo())
                        .createdAt(value.getCreatedAt())
                        .build())
                .toList();
        return SpecificationInfo.builder()
                .id(specification.getId())
                .spuId(specification.getSpuId())
                .specCode(specification.getSpecCode())
                .specName(specification.getSpecName())
                .sortNo(specification.getSortNo())
                .createdAt(specification.getCreatedAt())
                .values(valueInfos)
                .build();
    }
}
