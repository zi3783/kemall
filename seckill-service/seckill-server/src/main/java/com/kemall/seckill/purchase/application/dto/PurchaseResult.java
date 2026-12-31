package com.kemall.seckill.purchase.application.dto;

import com.kemall.seckill.api.contract.SeckillRequestStatus;
import com.kemall.seckill.purchase.domain.model.PurchaseRequestRecord;

/**
 * 抢购结果（对外视图）。
 */
public record PurchaseResult(String requestNo,
                             String status,
                             String statusLabel,
                             long seckillSkuId,
                             long skuId,
                             int quantity,
                             Integer bucketId,
                             String message) {

    public static PurchaseResult of(String requestNo, SeckillRequestStatus status, PurchaseRequestRecord requestRecord) {
        return new PurchaseResult(requestNo, status.code(), status.label(), requestRecord.seckillSkuId(),
                requestRecord.skuId(), requestRecord.quantity(), requestRecord.bucketId(), requestRecord.message());
    }

    public static PurchaseResult of(String requestNo, SeckillRequestStatus status, long seckillSkuId,
                                    long skuId, int quantity, Integer bucketId, String message) {
        return new PurchaseResult(requestNo, status.code(), status.label(), seckillSkuId, skuId,
                quantity, bucketId, message);
    }
}
