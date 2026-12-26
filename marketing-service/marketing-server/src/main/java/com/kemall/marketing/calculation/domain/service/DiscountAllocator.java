package com.kemall.marketing.calculation.domain.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 优惠分摊器：按权重比例把优惠金额分摊到明细行，尾差并入最后一个元素。
 *
 * <p>调用方需保证 totalDiscount 不大于权重合计，且 keys 已按明细行号升序排列。</p>
 */
@Component
public class DiscountAllocator {

    /**
     * @param totalDiscount 待分摊的总优惠金额
     * @param keys          分摊目标（明细行号），需升序
     * @param weights       与 keys 对应的权重（行金额）
     * @return key → 分摊金额，保持 keys 顺序
     */
    public Map<Long, Long> allocate(long totalDiscount, List<Long> keys, List<Long> weights) {
        Map<Long, Long> result = new LinkedHashMap<>();
        if (totalDiscount <= 0 || keys == null || keys.isEmpty() || weights == null || weights.size() != keys.size()) {
            return result;
        }
        long weightSum = 0L;
        for (Long weight : weights) {
            weightSum += weight == null ? 0L : weight;
        }
        if (weightSum <= 0L) {
            return result;
        }
        long allocated = 0L;
        for (int i = 0; i < keys.size(); i++) {
            long share;
            if (i == keys.size() - 1) {
                share = totalDiscount - allocated;
            } else {
                long weight = weights.get(i) == null ? 0L : weights.get(i);
                share = totalDiscount * weight / weightSum;
            }
            allocated += share;
            result.put(keys.get(i), share);
        }
        return result;
    }

    /**
     * 筛选命中范围内的明细行号（升序）。
     */
    public List<Long> sortedLineNos(List<Long> lineNos) {
        List<Long> sorted = new ArrayList<>(lineNos);
        sorted.sort(Long::compareTo);
        return sorted;
    }
}
