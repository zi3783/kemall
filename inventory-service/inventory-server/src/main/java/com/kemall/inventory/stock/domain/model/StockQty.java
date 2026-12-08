package com.kemall.inventory.stock.domain.model;

import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;

/**
 * 库存数量值对象：实物在库 / 预占 / 安全库存。
 *
 * <p>可用量为派生值不落库：{@code available = max(onHand - reserved - safety, 0)}。</p>
 */
public record StockQty(long onHand, long reserved, long safety) {

    public StockQty {
        if (onHand < 0 || reserved < 0 || safety < 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        if (reserved > onHand) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
    }

    /**
     * 可用库存（派生，不落库）。
     */
    public long available() {
        return Math.max(onHand - reserved - safety, 0);
    }

    /**
     * 入库：实物在库增加指定数量。
     */
    public StockQty inbound(long quantity) {
        requirePositive(quantity);
        return new StockQty(onHand + quantity, reserved, safety);
    }

    /**
     * 调整：实物在库变化指定增量（可正可负）。
     *
     * <p>调整后必须满足 {@code on_hand >= reserved + safety}，否则可用量被透支，拒绝变更。</p>
     */
    public StockQty adjust(long delta) {
        long target = onHand + delta;
        if (target < 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        if (target < reserved + safety) {
            throw new StockBusinessException(StockErrorCode.STOCK_AVAILABLE_INSUFFICIENT);
        }
        return new StockQty(target, reserved, safety);
    }

    private static void requirePositive(long quantity) {
        if (quantity <= 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
    }
}
