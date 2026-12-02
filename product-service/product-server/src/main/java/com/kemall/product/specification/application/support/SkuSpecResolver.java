package com.kemall.product.specification.application.support;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.product.api.dto.specification.SkuSpecificationBindItem;
import com.kemall.product.specification.domain.exception.SpecificationBusinessException;
import com.kemall.product.specification.domain.exception.SpecificationErrorCode;
import com.kemall.product.specification.domain.model.SkuSpecification;
import com.kemall.product.specification.domain.model.Specification;
import com.kemall.product.specification.domain.model.SpecificationValue;
import com.kemall.product.specification.domain.repository.SpecificationRepository;
import com.kemall.product.specification.domain.repository.SpecificationValueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * SKU 规格组合解析器：校验绑定完整性、归属，并计算规范化 JSON 与哈希。
 *
 * <p>被 SKU 规格绑定接口（M5）与 SKU 创建/修改（M8）共用，避免规则重复。</p>
 */
@Component
@RequiredArgsConstructor
public class SkuSpecResolver {

    private final SpecificationRepository specificationRepository;

    private final SpecificationValueRepository specificationValueRepository;

    private final SpecHashCalculator specHashCalculator;

    /**
     * 解析并校验 SKU 规格绑定。
     *
     * @param items 规格绑定项；无规格商品传空集合
     * @return 规范化结果，包含可落库的 spec_json、spec_hash 与待写入的绑定记录
     */
    public ResolvedSpec resolve(long tenantId, long shopId, Long spuId, Long skuId,
                                List<SkuSpecificationBindItem> items) {
        List<Specification> specifications = specificationRepository.findBySpuId(tenantId, shopId, spuId);
        List<SkuSpecificationBindItem> safeItems = items == null ? List.of() : items;

        if (specifications.isEmpty()) {
            if (!safeItems.isEmpty()) {
                throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_BINDING_MISMATCH,
                        Map.of("spuId", spuId, "reason", "无规格商品不允许绑定规格值"));
            }
            String emptyJson = SpecHashCalculator.EMPTY_SPEC_JSON;
            return new ResolvedSpec(emptyJson, specHashCalculator.hash(emptyJson), List.of());
        }

        if (safeItems.size() != specifications.size()) {
            throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_BINDING_INCOMPLETE,
                    Map.of("spuId", spuId, "expected", specifications.size(), "actual", safeItems.size()));
        }

        Map<Long, Specification> specById = specifications.stream()
                .collect(Collectors.toMap(Specification::getId, Function.identity()));
        Set<Long> covered = new HashSet<>();
        TreeMap<String, String> specJson = new TreeMap<>();
        List<SkuSpecification> bindings = new ArrayList<>(safeItems.size());

        for (SkuSpecificationBindItem item : safeItems) {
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
                    .findByIdInScope(tenantId, shopId, spuId, item.getSpecificationValueId())
                    .orElseThrow(() -> new SpecificationBusinessException(
                            SpecificationErrorCode.SPEC_BINDING_MISMATCH,
                            Map.of("spuId", spuId, "specificationValueId", item.getSpecificationValueId())));
            if (!specification.getId().equals(value.getSpecificationId())) {
                throw new SpecificationBusinessException(SpecificationErrorCode.SPEC_BINDING_MISMATCH,
                        Map.of("spuId", spuId, "specificationId", specification.getId(),
                                "specificationValueId", value.getId(),
                                "reason", "规格值不属于该规格维度"));
            }
            specJson.put(specification.getSpecCode(), value.getValueCode());
            bindings.add(SkuSpecification.builder()
                    .id(IdWorker.getId())
                    .tenantId(tenantId)
                    .shopId(shopId)
                    .spuId(spuId)
                    .skuId(skuId)
                    .specificationId(specification.getId())
                    .specificationValueId(value.getId())
                    .build());
        }

        String canonicalJson = specHashCalculator.canonicalJson(specJson);
        return new ResolvedSpec(canonicalJson, specHashCalculator.hash(canonicalJson), bindings);
    }

    /**
     * 规格解析结果。
     *
     * @param specJson 规范化 JSON（键按规格编码升序）
     * @param specHash SHA-256 小写十六进制
     * @param bindings 待写入 product_sku_specification 的记录
     */
    public record ResolvedSpec(String specJson, String specHash, List<SkuSpecification> bindings) {
    }
}
