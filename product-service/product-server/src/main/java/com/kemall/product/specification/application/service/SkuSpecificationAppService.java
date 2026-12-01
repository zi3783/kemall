package com.kemall.product.specification.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.product.api.dto.specification.BindSkuSpecificationsRequest;
import com.kemall.product.api.dto.specification.SkuSpecificationBindItem;
import com.kemall.product.api.dto.specification.SkuSpecificationDetail;
import com.kemall.product.api.dto.specification.SkuSpecificationInfo;
import com.kemall.product.api.dto.specification.SpecCombination;
import com.kemall.product.api.dto.specification.SpecCombinationValue;
import com.kemall.product.specification.application.support.SpecHashCalculator;
import com.kemall.product.specification.application.support.SpecificationScopeFactory;
import com.kemall.product.specification.domain.exception.SpecificationBusinessException;
import com.kemall.product.specification.domain.exception.SpecificationErrorCode;
import com.kemall.product.specification.domain.model.SkuSpecification;
import com.kemall.product.specification.domain.model.Specification;
import com.kemall.product.specification.domain.model.SpecificationValue;
import com.kemall.product.specification.domain.repository.SkuSpecificationRepository;
import com.kemall.product.specification.domain.repository.SpecificationRepository;
import com.kemall.product.specification.domain.repository.SpecificationValueRepository;
import com.kemall.product.specification.infrastructure.persistence.mapper.SkuSpecReferenceMapper;
import com.kemall.product.specification.infrastructure.persistence.mapper.SkuSpecSnapshot;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * SKU 规格组合应用服务。
 *
 * <p>负责笛卡尔积组合生成、组合合法性校验、SKU 规格绑定与查询、规范化与哈希计算。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SkuSpecificationAppService {

    /** 组合数量上限，防止笛卡尔积爆炸。 */
    private static final int MAX_COMBINATIONS = 200;

    private static final TypeReference<Map<String, String>> SPEC_JSON_TYPE = new TypeReference<>() {
    };

    private final SpecificationRepository specificationRepository;

    private final SpecificationValueRepository specificationValueRepository;

    private final SkuSpecificationRepository skuSpecificationRepository;

    private final SkuSpecReferenceMapper skuSpecReferenceMapper;

    private final SpecHashCalculator specHashCalculator;

    private final ObjectMapper objectMapper;

    /**
     * 生成规格组合（多规格笛卡尔积）；无规格商品返回单个空组合。
     */
    public List<SpecCombination> generateCombinations(SpecificationScopeFactory.ShopScope scope, Long spuId) {
        validateSpu(scope, spuId);
        List<Specification> specifications = specificationRepository.findBySpuId(
                scope.tenantId(), scope.shopId(), spuId);
        if (specifications.isEmpty()) {
            return List.of(SpecCombination.builder()
                    .values(List.of())
                    .specJson(Map.of())
                    .specHash(specHashCalculator.emptyHash())
                    .build());
        }
        Map<Long, List<SpecificationValue>> valuesBySpecification = specificationValueRepository
                .findBySpecificationIds(specifications.stream().map(Specification::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(SpecificationValue::getSpecificationId));
        long total = 1L;
        for (Specification specification : specifications) {
            List<SpecificationValue> values = valuesBySpecification.get(specification.getId());
            if (values == null || values.isEmpty()) {
                throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_COMBINATION_INVALID,
                        Map.of("spuId", spuId, "specificationId", specification.getId(),
                                "reason", "规格维度下没有规格值"));
            }
            total *= values.size();
            if (total > MAX_COMBINATIONS) {
                throw new SpecificationBusinessException(
                        SpecificationErrorCode.SPEC_COMBINATION_LIMIT_EXCEEDED,
                        Map.of("spuId", spuId, "limit", MAX_COMBINATIONS));
            }
        }
        List<SpecCombination> combinations = new ArrayList<>((int) total);
        backtrack(specifications, valuesBySpecification, 0, new ArrayList<>(), combinations);
        return combinations;
    }

    /** SKU 规格查询。 */
    public SkuSpecificationInfo query(SpecificationScopeFactory.ShopScope scope, Long spuId, Long skuId) {
        validateSpu(scope, spuId);
        SkuSpecSnapshot snapshot = requireSku(scope, spuId, skuId);
        List<SkuSpecification> bindings = skuSpecificationRepository
                .findBySkuId(scope.tenantId(), scope.shopId(), spuId, skuId);
        if (bindings.isEmpty()) {
            return SkuSpecificationInfo.builder()
                    .skuId(skuId)
                    .spuId(spuId)
                    .specJson(parseSpecJson(snapshot.getSpecJson()))
                    .specHash(snapshot.getSpecHash())
                    .items(List.of())
                    .build();
        }
        Map<Long, Specification> specifications = specificationRepository
                .findBySpuId(scope.tenantId(), scope.shopId(), spuId)
                .stream()
                .collect(Collectors.toMap(Specification::getId, Function.identity()));
        Map<Long, SpecificationValue> values = specificationValueRepository
                .findBySpecificationIds(bindings.stream()
                        .map(SkuSpecification::getSpecificationId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(SpecificationValue::getId, Function.identity()));
        List<SkuSpecificationDetail> items = bindings.stream()
                .map(binding -> {
                    Specification specification = specifications.get(binding.getSpecificationId());
                    SpecificationValue value = values.get(binding.getSpecificationValueId());
                    if (specification == null || value == null) {
                        return null;
                    }
                    return SkuSpecificationDetail.builder()
                            .specificationId(specification.getId())
                            .specCode(specification.getSpecCode())
                            .specName(specification.getSpecName())
                            .specificationValueId(value.getId())
                            .valueCode(value.getValueCode())
                            .valueName(value.getValueName())
                            .build();
                })
                .filter(java.util.Objects::nonNull)
                .toList();
        return SkuSpecificationInfo.builder()
                .skuId(skuId)
                .spuId(spuId)
                .specJson(parseSpecJson(snapshot.getSpecJson()))
                .specHash(snapshot.getSpecHash())
                .items(items)
                .build();
    }

    /**
     * SKU 规格绑定（整体覆盖）：必须覆盖 SPU 全部规格维度，且同一组合不可重复。
     */
    @Transactional(rollbackFor = Exception.class)
    public SkuSpecificationInfo bind(SpecificationScopeFactory.ShopScope scope, Long spuId, Long skuId,
                                     BindSkuSpecificationsRequest request) {
        validateSpu(scope, spuId);
        requireSku(scope, spuId, skuId);
        List<Specification> specifications = specificationRepository.findBySpuId(
                scope.tenantId(), scope.shopId(), spuId);
        List<SkuSpecificationBindItem> items = request.getItems();

        TreeMap<String, String> specJson = new TreeMap<>();
        List<SkuSpecification> bindings = new ArrayList<>();
        if (specifications.isEmpty()) {
            if (!items.isEmpty()) {
                throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_BINDING_MISMATCH,
                        Map.of("spuId", spuId, "reason", "无规格商品不允许绑定规格值"));
            }
        } else {
            if (items.size() != specifications.size()) {
                throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_BINDING_INCOMPLETE,
                        Map.of("spuId", spuId, "expected", specifications.size(), "actual", items.size()));
            }
            Map<Long, Specification> specById = specifications.stream()
                    .collect(Collectors.toMap(Specification::getId, Function.identity()));
            Set<Long> covered = new HashSet<>();
            for (SkuSpecificationBindItem item : items) {
                Specification specification = specById.get(item.getSpecificationId());
                if (specification == null) {
                    throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_BINDING_MISMATCH,
                            Map.of("spuId", spuId, "specificationId", item.getSpecificationId()));
                }
                if (!covered.add(specification.getId())) {
                    throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_BINDING_MISMATCH,
                            Map.of("spuId", spuId, "specificationId", specification.getId(),
                                    "reason", "同一规格维度重复绑定"));
                }
                SpecificationValue value = specificationValueRepository
                        .findByIdInScope(scope.tenantId(), scope.shopId(), spuId, item.getSpecificationValueId())
                        .orElseThrow(() -> new SpecificationBusinessException(
                                SpecificationErrorCode.SPEC_BINDING_MISMATCH,
                                Map.of("spuId", spuId,
                                        "specificationValueId", item.getSpecificationValueId())));
                if (!specification.getId().equals(value.getSpecificationId())) {
                    throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_BINDING_MISMATCH,
                            Map.of("spuId", spuId, "specificationId", specification.getId(),
                                    "specificationValueId", value.getId(),
                                    "reason", "规格值不属于该规格维度"));
                }
                specJson.put(specification.getSpecCode(), value.getValueCode());
                bindings.add(SkuSpecification.builder()
                        .id(IdWorker.getId())
                        .tenantId(scope.tenantId())
                        .shopId(scope.shopId())
                        .spuId(spuId)
                        .skuId(skuId)
                        .specificationId(specification.getId())
                        .specificationValueId(value.getId())
                        .build());
            }
        }

        String canonicalJson = specJson.isEmpty()
                ? SpecHashCalculator.EMPTY_SPEC_JSON
                : specHashCalculator.canonicalJson(specJson);
        String specHash = specHashCalculator.hash(canonicalJson);
        if (skuSpecReferenceMapper.countSkuBySpecHash(scope.tenantId(), scope.shopId(), spuId, specHash, skuId) > 0) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_COMBINATION_DUPLICATED,
                    Map.of("spuId", spuId, "skuId", skuId, "specHash", specHash));
        }

        skuSpecificationRepository.deleteBySkuId(scope.tenantId(), scope.shopId(), skuId);
        for (SkuSpecification binding : bindings) {
            skuSpecificationRepository.insert(binding);
        }
        int updated = skuSpecReferenceMapper.updateSkuSpec(
                scope.tenantId(), scope.shopId(), skuId, canonicalJson, specHash);
        if (updated == 0) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SKU_NOT_FOUND,
                    Map.of("spuId", spuId, "skuId", skuId));
        }
        log.info("[SKU-SPEC] 绑定规格 spuId={} skuId={} size={} hash={}",
                spuId, skuId, bindings.size(), specHash);
        return query(scope, spuId, skuId);
    }

    private void backtrack(List<Specification> specifications,
                           Map<Long, List<SpecificationValue>> valuesBySpecification,
                           int index,
                           List<SpecCombinationValue> current,
                           List<SpecCombination> result) {
        if (index == specifications.size()) {
            TreeMap<String, String> specJson = new TreeMap<>();
            List<SpecCombinationValue> values = new ArrayList<>(current);
            for (SpecCombinationValue value : values) {
                specJson.put(value.getSpecCode(), value.getValueCode());
            }
            String json = specHashCalculator.canonicalJson(specJson);
            result.add(SpecCombination.builder()
                    .values(values)
                    .specJson(new LinkedHashMap<>(specJson))
                    .specHash(specHashCalculator.hash(json))
                    .build());
            return;
        }
        Specification specification = specifications.get(index);
        for (SpecificationValue value : valuesBySpecification.get(specification.getId())) {
            current.add(SpecCombinationValue.builder()
                    .specificationId(specification.getId())
                    .specCode(specification.getSpecCode())
                    .specificationValueId(value.getId())
                    .valueCode(value.getValueCode())
                    .build());
            backtrack(specifications, valuesBySpecification, index + 1, current, result);
            current.remove(current.size() - 1);
        }
    }

    private void validateSpu(SpecificationScopeFactory.ShopScope scope, Long spuId) {
        if (skuSpecReferenceMapper.countSpu(scope.tenantId(), scope.shopId(), spuId) == 0) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_SPU_NOT_FOUND,
                    Map.of("spuId", spuId));
        }
    }

    private SkuSpecSnapshot requireSku(SpecificationScopeFactory.ShopScope scope, Long spuId, Long skuId) {
        if (skuSpecReferenceMapper.countSku(scope.tenantId(), scope.shopId(), spuId, skuId) == 0) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SKU_NOT_FOUND,
                    Map.of("spuId", spuId, "skuId", skuId));
        }
        SkuSpecSnapshot snapshot = skuSpecReferenceMapper.selectSkuSpec(
                scope.tenantId(), scope.shopId(), skuId);
        if (snapshot == null) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SKU_NOT_FOUND,
                    Map.of("spuId", spuId, "skuId", skuId));
        }
        return snapshot;
    }

    private Map<String, String> parseSpecJson(String specJson) {
        if (specJson == null || specJson.isBlank()) {
            return new HashMap<>();
        }
        try {
            return objectMapper.readValue(specJson, SPEC_JSON_TYPE);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("SKU 规格 JSON 解析失败", e);
        }
    }
}
