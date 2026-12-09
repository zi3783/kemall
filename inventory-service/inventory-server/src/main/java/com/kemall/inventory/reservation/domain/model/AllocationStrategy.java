package com.kemall.inventory.reservation.domain.model;

import com.kemall.inventory.reservation.domain.exception.ReservationBusinessException;
import com.kemall.inventory.reservation.domain.exception.ReservationErrorCode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 库存分配策略（纯逻辑，无框架依赖）。
 *
 * <p>规则：</p>
 * <ul>
 *     <li>候选排序：店铺自有仓（stockShopId&gt;0）优先于租户共享仓（stockShopId=0），
 *     组内按绑定 priority 升序、bindingId 升序（稳定顺序）；</li>
 *     <li>逐订单行按候选顺序尽量填满，允许一行拆分到多仓、多行同仓累加；</li>
 *     <li>任一行可用量合计不足时整体失败（all-or-nothing，分配阶段不产生任何写操作）。</li>
 * </ul>
 */
public final class AllocationStrategy {

    private AllocationStrategy() {
    }

    /**
     * 分配计划输入行。
     *
     * @param orderLineNo 订单行号
     * @param skuId       SKU
     * @param quantity    需求数量（>0）
     */
    public record AllocationLine(String orderLineNo, long skuId, long quantity) {
    }

    /**
     * 产出分配计划：每行 × 每仓一条分配记录。
     *
     * @throws ReservationBusinessException 任一行合计可用量不足（44062）
     */
    public static List<StockAllocation> allocate(List<AllocationLine> lines,
                                                 Map<Long, List<AllocationCandidate>> candidatesBySku) {
        List<StockAllocation> allocations = new ArrayList<>();
        for (AllocationLine line : lines) {
            if (line.quantity() <= 0) {
                throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_QTY_INVALID);
            }
            List<AllocationCandidate> candidates =
                    candidatesBySku.getOrDefault(line.skuId(), List.of())
                            .stream().sorted(CANDIDATE_ORDER).toList();
            long remaining = line.quantity();
            long totalAvailable = 0;
            for (AllocationCandidate candidate : candidates) {
                totalAvailable += candidate.availableQty();
            }
            if (totalAvailable < remaining) {
                throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_AVAILABLE_INSUFFICIENT);
            }
            for (AllocationCandidate candidate : candidates) {
                if (remaining == 0) {
                    break;
                }
                long take = Math.min(remaining, candidate.availableQty());
                if (take <= 0) {
                    continue;
                }
                allocations.add(new StockAllocation(line.orderLineNo(), line.skuId(),
                        candidate.warehouseId(), candidate.stockShopId(), candidate.stockId(), take));
                remaining -= take;
            }
        }
        return allocations;
    }

    /**
     * 候选排序：店铺自有仓优先，组内 priority 升序、bindingId 升序。
     */
    private static final Comparator<AllocationCandidate> CANDIDATE_ORDER = (a, b) -> {
        boolean sharedA = a.stockShopId() == 0;
        boolean sharedB = b.stockShopId() == 0;
        if (sharedA != sharedB) {
            // 店铺自有仓（shared=false）排在租户共享仓（shared=true）之前
            return Boolean.compare(sharedA, sharedB);
        }
        int c = Integer.compare(
                a.priority() == null ? Integer.MAX_VALUE : a.priority(),
                b.priority() == null ? Integer.MAX_VALUE : b.priority());
        if (c != 0) {
            return c;
        }
        return Long.compare(
                a.bindingId() == null ? Long.MAX_VALUE : a.bindingId(),
                b.bindingId() == null ? Long.MAX_VALUE : b.bindingId());
    };
}
