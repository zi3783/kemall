package com.kemall.product.sku.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.product.api.dto.sku.CreateSkuRequest;
import com.kemall.product.api.dto.sku.SkuInfo;
import com.kemall.product.api.dto.sku.UpdateSkuRequest;
import com.kemall.product.api.dto.specification.SkuSpecificationDetail;
import com.kemall.product.sku.application.support.SkuAbilityChecker;
import com.kemall.product.sku.application.support.SkuScopeFactory;
import com.kemall.product.sku.domain.exception.SkuBusinessException;
import com.kemall.product.sku.domain.exception.SkuErrorCode;
import com.kemall.product.sku.domain.model.Sku;
import com.kemall.product.sku.domain.repository.SkuRepository;
import com.kemall.product.sku.infrastructure.persistence.mapper.SkuReferenceMapper;
import com.kemall.product.specification.application.support.SkuSpecComposer;
import com.kemall.product.specification.application.support.SkuSpecResolver;
import com.kemall.product.specification.domain.model.SkuSpecification;
import com.kemall.product.specification.domain.repository.SkuSpecificationRepository;
import com.kemall.product.sync.domain.repository.SyncVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * SKU 应用服务：基础资料、价格、状态与规格绑定。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SkuAppService {

    private static final int SPU_ON_SHELF = 1;

    private static final String DEFAULT_CURRENCY = "TWD";

    private static final Pattern CURRENCY_PATTERN = Pattern.compile("^[A-Z]{3}$");

    private static final TypeReference<Map<String, String>> SPEC_JSON_TYPE = new TypeReference<>() {
    };

    private final SkuRepository skuRepository;

    private final SkuReferenceMapper skuReferenceMapper;

    private final SkuSpecificationRepository skuSpecificationRepository;

    private final SkuSpecResolver skuSpecResolver;

    private final SkuSpecComposer skuSpecComposer;

    private final SkuAbilityChecker skuAbilityChecker;

    private final ObjectMapper objectMapper;

    private final SyncVersionRepository syncVersionRepository;

    public List<SkuInfo> list(SkuScopeFactory.ShopScope scope, Long spuId, Integer status, String keyword) {
        requireSpu(scope, spuId);
        List<Sku> skus = skuRepository.findBySpuId(scope.tenantId(), scope.shopId(), spuId, status, keyword);
        if (skus.isEmpty()) {
            return List.of();
        }
        Map<Long, List<SkuSpecification>> bindingsBySku = skuSpecificationRepository
                .findBySpuId(scope.tenantId(), scope.shopId(), spuId)
                .stream()
                .collect(Collectors.groupingBy(SkuSpecification::getSkuId));
        SkuSpecComposer.Context context = skuSpecComposer.loadContext(
                scope.tenantId(), scope.shopId(), spuId);
        boolean canReadCost = skuAbilityChecker.canReadCost();
        return skus.stream()
                .map(sku -> toInfo(sku, skuSpecComposer.compose(context,
                        bindingsBySku.getOrDefault(sku.getId(), List.of())), canReadCost))
                .toList();
    }

    public SkuInfo get(SkuScopeFactory.ShopScope scope, Long spuId, Long skuId) {
        requireSpu(scope, spuId);
        Sku sku = requireSku(scope, spuId, skuId);
        List<SkuSpecification> bindings = skuSpecificationRepository
                .findBySkuId(scope.tenantId(), scope.shopId(), spuId, skuId);
        List<SkuSpecificationDetail> details = skuSpecComposer.compose(
                skuSpecComposer.loadContext(scope.tenantId(), scope.shopId(), spuId), bindings);
        return toInfo(sku, details, skuAbilityChecker.canReadCost());
    }

    @Transactional(rollbackFor = Exception.class)
    public SkuInfo create(SkuScopeFactory.ShopScope scope, Long spuId, CreateSkuRequest request) {
        requireSpu(scope, spuId);
        if (skuRepository.existsByCode(scope.tenantId(), scope.shopId(), request.getSkuCode(), null)) {
            throw new SkuBusinessException(SkuErrorCode.SKU_CODE_DUPLICATED,
                    Map.of("skuCode", request.getSkuCode()));
        }
        String barcode = normalizeText(request.getBarcode());
        if (barcode != null
                && skuRepository.countByBarcode(scope.tenantId(), scope.shopId(), barcode, null) > 0) {
            throw new SkuBusinessException(SkuErrorCode.SKU_BARCODE_DUPLICATED, Map.of("barcode", barcode));
        }
        validatePrice(request.getSalePrice(), request.getMarketPrice(), request.getCostPrice());
        if (request.getCostPrice() != null && !skuAbilityChecker.canUpdateCost()) {
            throw new SkuBusinessException(SkuErrorCode.SKU_COST_FORBIDDEN, Map.of("field", "costPrice"));
        }
        String currency = normalizeCurrency(request.getCurrency(), DEFAULT_CURRENCY);

        long skuId = IdWorker.getId();
        SkuSpecResolver.ResolvedSpec resolved = skuSpecResolver.resolve(
                scope.tenantId(), scope.shopId(), spuId, skuId, request.getSpecItems());
        if (skuReferenceMapper.countBySpecHash(
                scope.tenantId(), scope.shopId(), spuId, resolved.specHash()) > 0) {
            throw new SkuBusinessException(SkuErrorCode.SKU_SPEC_DUPLICATED,
                    Map.of("spuId", spuId, "specHash", resolved.specHash()));
        }

        Sku sku = Sku.builder()
                .id(skuId)
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .spuId(spuId)
                .skuCode(request.getSkuCode())
                .skuName(normalizeText(request.getSkuName()))
                .barcode(barcode)
                .specJson(resolved.specJson())
                .specHash(resolved.specHash())
                .salePrice(request.getSalePrice())
                .marketPrice(request.getMarketPrice())
                .costPrice(request.getCostPrice())
                .currency(currency)
                .weightGram(request.getWeightGram())
                .status(Sku.STATUS_ENABLED)
                .build();
        try {
            skuRepository.insert(sku);
        } catch (DuplicateKeyException e) {
            throw new SkuBusinessException(SkuErrorCode.SKU_CODE_DUPLICATED,
                    Map.of("skuCode", request.getSkuCode()));
        }
        for (SkuSpecification binding : resolved.bindings()) {
            skuSpecificationRepository.insert(binding);
        }
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SKU] 新增 spuId={} skuId={} code={} hash={}",
                spuId, skuId, sku.getSkuCode(), resolved.specHash());
        return get(scope, spuId, skuId);
    }

    @Transactional(rollbackFor = Exception.class)
    public SkuInfo update(SkuScopeFactory.ShopScope scope, Long spuId, Long skuId, UpdateSkuRequest request) {
        requireSpu(scope, spuId);
        Sku current = requireSku(scope, spuId, skuId);

        String barcode = normalizeText(request.getBarcode());
        if (barcode != null && skuRepository.countByBarcode(
                scope.tenantId(), scope.shopId(), barcode, skuId) > 0) {
            throw new SkuBusinessException(SkuErrorCode.SKU_BARCODE_DUPLICATED, Map.of("barcode", barcode));
        }
        validatePrice(request.getSalePrice(), request.getMarketPrice(), request.getCostPrice());

        boolean costChanged = Boolean.TRUE.equals(request.getClearCostPrice()) || request.getCostPrice() != null;
        if (costChanged && !skuAbilityChecker.canUpdateCost()) {
            throw new SkuBusinessException(SkuErrorCode.SKU_COST_FORBIDDEN, Map.of("field", "costPrice"));
        }

        // 规格变更：上架中禁止
        if (request.getSpecItems() != null) {
            SkuSpecResolver.ResolvedSpec resolved = skuSpecResolver.resolve(
                    scope.tenantId(), scope.shopId(), spuId, skuId, request.getSpecItems());
            boolean changed = !resolved.specHash().equals(current.getSpecHash());
            if (changed && isSpuOnShelf(scope, spuId)) {
                throw new SkuBusinessException(SkuErrorCode.SKU_SPEC_LOCKED_ON_SHELF, Map.of("spuId", spuId));
            }
            if (changed) {
                if (skuReferenceMapper.countBySpecHashExcluding(
                        scope.tenantId(), scope.shopId(), spuId, resolved.specHash(), skuId) > 0) {
                    throw new SkuBusinessException(SkuErrorCode.SKU_SPEC_DUPLICATED,
                            Map.of("spuId", spuId, "specHash", resolved.specHash()));
                }
                skuSpecificationRepository.deleteBySkuId(scope.tenantId(), scope.shopId(), skuId);
                for (SkuSpecification binding : resolved.bindings()) {
                    skuSpecificationRepository.insert(binding);
                }
                skuRepository.updateSpec(skuId, resolved.specJson(), resolved.specHash());
            }
        }

        current.setSkuName(normalizeText(request.getSkuName()));
        current.setBarcode(barcode);
        if (request.getSalePrice() != null) {
            current.setSalePrice(request.getSalePrice());
        }
        current.setMarketPrice(request.getMarketPrice());
        if (Boolean.TRUE.equals(request.getClearCostPrice())) {
            current.setCostPrice(null);
        } else if (request.getCostPrice() != null) {
            current.setCostPrice(request.getCostPrice());
        }
        current.setCurrency(normalizeCurrency(request.getCurrency(), current.getCurrency()));
        current.setWeightGram(request.getWeightGram());
        skuRepository.updateBasic(current);

        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SKU] 修改 spuId={} skuId={}", spuId, skuId);
        return get(scope, spuId, skuId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(SkuScopeFactory.ShopScope scope, Long spuId, Long skuId) {
        requireSpu(scope, spuId);
        requireSku(scope, spuId, skuId);
        if (isSpuOnShelf(scope, spuId)) {
            throw new SkuBusinessException(SkuErrorCode.SKU_DELETE_ON_SHELF, Map.of("spuId", spuId, "skuId", skuId));
        }
        skuReferenceMapper.deleteSpecBindings(scope.tenantId(), scope.shopId(), skuId);
        skuRepository.softDelete(skuId);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SKU] 删除 spuId={} skuId={}", spuId, skuId);
    }

    @Transactional(rollbackFor = Exception.class)
    public SkuInfo changeStatus(SkuScopeFactory.ShopScope scope, Long spuId, Long skuId, Integer status) {
        requireSpu(scope, spuId);
        requireSku(scope, spuId, skuId);
        if (status == null || (status != Sku.STATUS_ENABLED && status != Sku.STATUS_DISABLED)) {
            throw new SkuBusinessException(SkuErrorCode.SKU_STATUS_INVALID, Map.of("status", String.valueOf(status)));
        }
        skuRepository.updateStatus(skuId, status);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[SKU] 状态变更 spuId={} skuId={} status={}", spuId, skuId, status);
        return get(scope, spuId, skuId);
    }

    private Integer requireSpuStatus(SkuScopeFactory.ShopScope scope, Long spuId) {
        Integer status = skuReferenceMapper.selectSpuStatus(scope.tenantId(), scope.shopId(), spuId);
        if (status == null) {
            throw new SkuBusinessException(SkuErrorCode.SKU_SPU_NOT_FOUND, Map.of("spuId", spuId));
        }
        return status;
    }

    private void requireSpu(SkuScopeFactory.ShopScope scope, Long spuId) {
        requireSpuStatus(scope, spuId);
    }

    private boolean isSpuOnShelf(SkuScopeFactory.ShopScope scope, Long spuId) {
        return requireSpuStatus(scope, spuId) == SPU_ON_SHELF;
    }

    private Sku requireSku(SkuScopeFactory.ShopScope scope, Long spuId, Long skuId) {
        return skuRepository.findByIdInScope(scope.tenantId(), scope.shopId(), spuId, skuId)
                .orElseThrow(() -> new SkuBusinessException(SkuErrorCode.SKU_NOT_FOUND,
                        Map.of("spuId", spuId, "skuId", skuId)));
    }

    private void validatePrice(Long salePrice, Long marketPrice, Long costPrice) {
        if ((salePrice != null && salePrice < 0)
                || (marketPrice != null && marketPrice < 0)
                || (costPrice != null && costPrice < 0)) {
            throw new SkuBusinessException(SkuErrorCode.SKU_PRICE_INVALID,
                    Map.of("salePrice", String.valueOf(salePrice),
                            "marketPrice", String.valueOf(marketPrice),
                            "costPrice", String.valueOf(costPrice)));
        }
    }

    private String normalizeCurrency(String currency, String fallback) {
        if (!StringUtils.hasText(currency)) {
            return StringUtils.hasText(fallback) ? fallback : DEFAULT_CURRENCY;
        }
        String normalized = currency.trim().toUpperCase();
        if (!CURRENCY_PATTERN.matcher(normalized).matches()) {
            throw new SkuBusinessException(SkuErrorCode.SKU_CURRENCY_INVALID, Map.of("currency", currency));
        }
        return normalized;
    }

    private String normalizeText(String text) {
        return StringUtils.hasText(text) ? text.trim() : null;
    }

    private SkuInfo toInfo(Sku sku, List<SkuSpecificationDetail> details, boolean canReadCost) {
        return SkuInfo.builder()
                .id(sku.getId())
                .spuId(sku.getSpuId())
                .skuCode(sku.getSkuCode())
                .skuName(sku.getSkuName())
                .barcode(sku.getBarcode())
                .salePrice(sku.getSalePrice())
                .marketPrice(sku.getMarketPrice())
                .costPrice(canReadCost ? sku.getCostPrice() : null)
                .currency(sku.getCurrency())
                .weightGram(sku.getWeightGram())
                .status(sku.getStatus())
                .specJson(parseSpecJson(sku.getSpecJson()))
                .specHash(sku.getSpecHash())
                .specName(skuSpecComposer.joinValueNames(details))
                .specItems(details)
                .createdAt(sku.getCreatedAt())
                .updatedAt(sku.getUpdatedAt())
                .build();
    }

    private Map<String, String> parseSpecJson(String specJson) {
        if (!StringUtils.hasText(specJson)) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(specJson, SPEC_JSON_TYPE);
        } catch (JsonProcessingException e) {
            log.warn("[SKU] 规格 JSON 解析失败 specJson={}", specJson);
            return new HashMap<>();
        }
    }
}
