package com.kemall.product.specification.application.support;

import com.kemall.product.api.dto.specification.SkuSpecificationDetail;
import com.kemall.product.specification.domain.model.SkuSpecification;
import com.kemall.product.specification.domain.model.Specification;
import com.kemall.product.specification.domain.model.SpecificationValue;
import com.kemall.product.specification.domain.repository.SpecificationRepository;
import com.kemall.product.specification.domain.repository.SpecificationValueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * SKU 规格明细组装器：把绑定记录还原为带规格/规格值名称的明细，并按规格维度排序。
 *
 * <p>列表场景可先 {@link #loadContext} 一次，再对每个 SKU 调用 {@link #compose}，避免 N+1 查询。</p>
 */
@Component
@RequiredArgsConstructor
public class SkuSpecComposer {

    private final SpecificationRepository specificationRepository;

    private final SpecificationValueRepository specificationValueRepository;

    /** 预加载 SPU 的规格维度与规格值。 */
    public Context loadContext(long tenantId, long shopId, Long spuId) {
        List<Specification> specifications = specificationRepository.findBySpuId(tenantId, shopId, spuId);
        Map<Long, Integer> specOrder = new HashMap<>();
        for (int i = 0; i < specifications.size(); i++) {
            specOrder.put(specifications.get(i).getId(), i);
        }
        Map<Long, Specification> specById = specifications.stream()
                .collect(Collectors.toMap(Specification::getId, Function.identity()));
        Map<Long, SpecificationValue> valueById = specifications.isEmpty()
                ? Map.of()
                : specificationValueRepository
                .findBySpecificationIds(specifications.stream().map(Specification::getId).toList())
                .stream()
                .collect(Collectors.toMap(SpecificationValue::getId, Function.identity()));
        return new Context(specOrder, specById, valueById);
    }

    /** 组装单个 SKU 的规格明细（按规格维度排序，缺失的维度自动跳过）。 */
    public List<SkuSpecificationDetail> compose(Context context, List<SkuSpecification> bindings) {
        if (bindings == null || bindings.isEmpty()) {
            return List.of();
        }
        return bindings.stream()
                .sorted(Comparator.comparingInt(
                        binding -> context.specOrder().getOrDefault(binding.getSpecificationId(), Integer.MAX_VALUE)))
                .map(binding -> {
                    Specification specification = context.specById().get(binding.getSpecificationId());
                    SpecificationValue value = context.valueById().get(binding.getSpecificationValueId());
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
                .filter(Objects::nonNull)
                .toList();
    }

    /** 组装规格名称，如「黑色 / S」。 */
    public String joinValueNames(List<SkuSpecificationDetail> details) {
        if (details == null || details.isEmpty()) {
            return null;
        }
        return details.stream()
                .map(SkuSpecificationDetail::getValueName)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" / "));
    }

    /**
     * 组装上下文。
     *
     * @param specOrder 规格 ID → 排序序号
     * @param specById 规格 ID → 规格
     * @param valueById 规格值 ID → 规格值
     */
    public record Context(Map<Long, Integer> specOrder,
                          Map<Long, Specification> specById,
                          Map<Long, SpecificationValue> valueById) {
    }
}
