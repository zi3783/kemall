package com.kemall.trade.order.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.util.Digests;
import com.kemall.trade.api.rpc.dto.AfterSaleLockLineRpc;
import com.kemall.trade.api.rpc.dto.AfterSaleLockRpcRequest;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotItemRpc;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotRpc;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcRequest;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcResult;
import com.kemall.trade.order.application.dto.RefundCommand;
import com.kemall.trade.order.application.dto.RefundLine;
import com.kemall.trade.order.application.dto.RefundResult;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.model.AfterSaleLock;
import com.kemall.trade.order.domain.model.PayStatus;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.model.TradeOrderItem;
import com.kemall.trade.order.domain.repository.AfterSaleLockRepository;
import com.kemall.trade.order.domain.repository.OrderRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 售后支撑应用服务：订单快照 / 售后数量预留释放 / 创建退款单。
 *
 * <p>预留记账：{@code trade_order_item.after_sale_locked_qty} 列 + {@code after_sale_lock}
 * 记录，明细行锁（订单聚合 FOR UPDATE）串行化同一订单的并发申请，满足跨服务累计防并发要求。
 * 事务内顺序：锁订单 → 幂等裁决 → 校验明细与余量 → 累加占用列 → 落预留记录。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleCommandAppService {

    private final OrderRepository orderRepository;

    private final AfterSaleLockRepository afterSaleLockRepository;

    private final RefundAppService refundAppService;

    /**
     * 查询订单售后快照（锁订单行）。
     */
    @Transactional(readOnly = true)
    public AfterSaleSnapshotRpc snapshot(Long tenantId, Long shopId, String orderNo) {
        TradeOrder order = requireOrder(tenantId, shopId, orderNo);
        return toSnapshotRpc(order);
    }

    /**
     * 预留售后数量（幂等按 aftersaleNo 裁决：同参重放返回快照，异参/已释放拒绝）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AfterSaleSnapshotRpc lockQuantity(String idempotencyKey, AfterSaleLockRpcRequest request) {
        requireIdempotencyKey(idempotencyKey);
        Long tenantId = requireTenant(request.getTenantId());
        String orderNo = request.getOrderNo();
        String aftersaleNo = requireAftersaleNo(request.getAftersaleNo());
        String requestHash = Digests.sha256Hex(normalizeRequest(request));

        TradeOrder order = requireOrder(tenantId, request.getShopId(), orderNo);

        List<AfterSaleLock> existing = afterSaleLockRepository.findByAftersaleNo(tenantId, aftersaleNo);
        if (!existing.isEmpty()) {
            return replayOrReject(existing, requestHash, order);
        }

        Map<Long, AfterSaleLockLineRpc> linesByItemId = validLines(request.getLines());
        Map<Long, TradeOrderItem> itemsById = order.getItems().stream()
                .collect(Collectors.toMap(TradeOrderItem::getId, Function.identity()));

        LocalDateTime now = LocalDateTime.now();
        List<AfterSaleLock> locks = new ArrayList<>(linesByItemId.size());
        for (Map.Entry<Long, AfterSaleLockLineRpc> entry : linesByItemId.entrySet()) {
            TradeOrderItem item = itemsById.get(entry.getKey());
            if (item == null || !item.getSkuId().equals(entry.getValue().getSkuId())) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                        Map.of("orderItemId", String.valueOf(entry.getKey())));
            }
            item.lockAfterSale(entry.getValue().getQuantity());
            locks.add(AfterSaleLock.create(IdWorker.getId(), tenantId, order.getShopId(), order.getId(),
                    orderNo, item.getId(), aftersaleNo, entry.getValue().getQuantity(), requestHash, now));
        }

        orderRepository.updateItemsAfterSaleLocked(order);
        // 明细按 orderItemId 升序落库，防死锁约定
        locks.sort(Comparator.comparing(AfterSaleLock::getOrderItemId));
        try {
            for (AfterSaleLock lock : locks) {
                afterSaleLockRepository.save(lock);
            }
        } catch (DuplicateKeyException e) {
            // 并发同售后单预留：唯一键兜底，按幂等冲突处理
            throw new OrderBusinessException(OrderErrorCode.ORDER_CONCURRENT_MODIFIED,
                    Map.of("aftersaleNo", aftersaleNo));
        }
        log.info("[TRADE][AFTERSALE] 售后数量预留成功 orderNo={} aftersaleNo={} lines={}",
                orderNo, aftersaleNo, locks.size());
        return toSnapshotRpc(order);
    }

    /**
     * 释放售后数量（幂等：已释放/部分释放按剩余占用继续释放至清零）。
     */
    @Transactional(rollbackFor = Exception.class)
    public AfterSaleSnapshotRpc releaseQuantity(Long tenantId, String aftersaleNo) {
        List<AfterSaleLock> locks = afterSaleLockRepository.findByAftersaleNo(tenantId, aftersaleNo);
        if (locks.isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                    Map.of("aftersaleNo", String.valueOf(aftersaleNo)));
        }
        String orderNo = locks.get(0).getOrderNo();
        TradeOrder order = requireOrder(tenantId, null, orderNo);
        Map<Long, TradeOrderItem> itemsById = order.getItems().stream()
                .collect(Collectors.toMap(TradeOrderItem::getId, Function.identity()));

        LocalDateTime now = LocalDateTime.now();
        for (AfterSaleLock lock : locks) {
            if (!lock.isLocked()) {
                continue;
            }
            TradeOrderItem item = itemsById.get(lock.getOrderItemId());
            if (item == null) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                        Map.of("orderItemId", String.valueOf(lock.getOrderItemId())));
            }
            item.releaseAfterSale(lock.getLockedQty());
            lock.markReleased(now);
            afterSaleLockRepository.update(lock);
        }
        orderRepository.updateItemsAfterSaleLocked(order);
        log.info("[TRADE][AFTERSALE] 售后数量释放完成 orderNo={} aftersaleNo={}", orderNo, aftersaleNo);
        return toSnapshotRpc(order);
    }

    /**
     * 创建退款单（复用 Trade 退款链路：退款单 + Pay 退款 + 可选库存补偿，同步返回终态）。
     */
    public AftersaleRefundRpcResult createRefund(String idempotencyKey, AftersaleRefundRpcRequest request) {
        requireIdempotencyKey(idempotencyKey);
        Long tenantId = requireTenant(request.getTenantId());
        RefundCommand command = RefundCommand.builder()
                .tenantId(tenantId)
                .orderNo(request.getOrderNo())
                .lines(request.getLines() == null ? List.of() : request.getLines().stream()
                        .map(line -> {
                            RefundLine refundLine = new RefundLine();
                            refundLine.setSkuId(line.getSkuId());
                            refundLine.setQuantity(line.getQuantity());
                            return refundLine;
                        }).toList())
                .reason(request.getReason())
                .idempotencyKey(idempotencyKey)
                .skipInventoryCompensate(Boolean.TRUE.equals(request.getSkipInventoryCompensate()))
                .build();
        RefundResult result = refundAppService.refundForAftersale(command);
        AftersaleRefundRpcResult rpc = new AftersaleRefundRpcResult();
        rpc.setOrderNo(result.getOrderNo());
        rpc.setRefundNo(result.getRefundNo());
        rpc.setRefundOrderId(result.getRefundOrderId());
        rpc.setRefundAmount(result.getRefundAmount());
        rpc.setTotalRefundedAmount(result.getTotalRefundedAmount());
        rpc.setFullyRefunded(result.isFullyRefunded());
        // 异步退款：仅受理，返回退款单当前状态（2 处理中）；终态由 trade-refund-status-changed 事件推进
        rpc.setRefundStatus(result.getRefundStatus() == null ? 2 : result.getRefundStatus());
        return rpc;
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /**
     * 幂等重放/拒绝：全部占用中且同参 → 返回快照；已释放 → 拒绝；异参 → 拒绝。
     */
    private AfterSaleSnapshotRpc replayOrReject(List<AfterSaleLock> existing, String requestHash,
                                                TradeOrder order) {
        boolean released = existing.stream().anyMatch(lock -> !lock.isLocked());
        if (released) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", "aftersale lock already released"));
        }
        if (!requestHash.equals(existing.get(0).getRequestHash())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", "idempotency request hash mismatch"));
        }
        log.info("[TRADE][AFTERSALE] 售后数量预留幂等重放 orderNo={} aftersaleNo={}",
                order.getOrderNo(), existing.get(0).getAftersaleNo());
        return toSnapshotRpc(order);
    }

    private Map<Long, AfterSaleLockLineRpc> validLines(List<AfterSaleLockLineRpc> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", "lines required"));
        }
        Map<Long, AfterSaleLockLineRpc> byItemId = new LinkedHashMap<>();
        for (AfterSaleLockLineRpc line : lines) {
            if (line.getOrderItemId() == null || line.getQuantity() == null || line.getQuantity() <= 0
                    || byItemId.containsKey(line.getOrderItemId())) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                        Map.of("orderItemId", String.valueOf(line.getOrderItemId())));
            }
            byItemId.put(line.getOrderItemId(), line);
        }
        return byItemId;
    }

    private TradeOrder requireOrder(Long tenantId, Long shopId, String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                    Map.of("rule", "orderNo required"));
        }
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (shopId != null && !shopId.equals(order.getShopId())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                    Map.of("orderNo", orderNo, "shopId", String.valueOf(shopId)));
        }
        // 售后窗口：已支付（30/40/50）；pay_status 已进入支付后语义
        if (!order.getStatus().isPaidState() || !order.getPayStatus().isPaidOrBeyond()
                || order.getPayStatus() == PayStatus.UNPAID) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_STATUS_INVALID,
                    Map.of("orderNo", orderNo, "status", order.getStatus().code(),
                            "payStatus", order.getPayStatus().code()));
        }
        return order;
    }

    private AfterSaleSnapshotRpc toSnapshotRpc(TradeOrder order) {
        AfterSaleSnapshotRpc snapshot = new AfterSaleSnapshotRpc();
        snapshot.setTenantId(order.getTenantId());
        snapshot.setShopId(order.getShopId());
        snapshot.setOrderId(order.getId());
        snapshot.setOrderNo(order.getOrderNo());
        snapshot.setUserId(order.getUserId());
        snapshot.setCurrency(order.getCurrency());
        snapshot.setOrderStatus(order.getStatus().code());
        snapshot.setPayStatus(order.getPayStatus().code());
        snapshot.setPayableAmount(order.getAmount().payableAmount());
        snapshot.setRefundedAmount(order.getAmount().refundedAmount());
        snapshot.setRefundingAmount(order.getAmount().refundingAmount());
        snapshot.setItems(order.getItems() == null ? List.of() : order.getItems().stream()
                .sorted(Comparator.comparing(TradeOrderItem::getId))
                .map(this::toSnapshotItemRpc)
                .toList());
        return snapshot;
    }

    private AfterSaleSnapshotItemRpc toSnapshotItemRpc(TradeOrderItem item) {
        AfterSaleSnapshotItemRpc rpc = new AfterSaleSnapshotItemRpc();
        rpc.setOrderItemId(item.getId());
        rpc.setSkuId(item.getSkuId());
        rpc.setProductName(item.getProductName());
        rpc.setSkuName(item.getSkuName());
        rpc.setSkuSpecJson(item.getSkuSpecJson());
        rpc.setMainImage(item.getMainImage());
        rpc.setQuantity(item.getQuantity());
        rpc.setUnitPrice(item.getUnitPrice());
        rpc.setOriginalAmount(item.getOriginalAmount());
        rpc.setDiscountAmount(item.getDiscountAmount());
        rpc.setPayableAmount(item.getPayableAmount());
        rpc.setRefundedQuantity(item.getRefundedQuantity());
        rpc.setRefundingQuantity(item.getRefundingQuantity());
        rpc.setAfterSaleLockedQuantity(item.getAfterSaleLockedQuantity());
        rpc.setAfterSaleAvailableQuantity(item.afterSaleAvailableQuantity());
        return rpc;
    }

    private String normalizeRequest(AfterSaleLockRpcRequest request) {
        String lines = request.getLines() == null ? "" : request.getLines().stream()
                .sorted(Comparator.comparing(AfterSaleLockLineRpc::getOrderItemId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(line -> line.getOrderItemId() + ":" + line.getSkuId() + ":" + line.getQuantity())
                .collect(Collectors.joining(","));
        return request.getTenantId() + "|" + request.getShopId() + "|" + request.getOrderNo()
                + "|" + request.getAftersaleNo() + "|" + lines;
    }

    private Long requireTenant(Long tenantId) {
        if (tenantId == null || tenantId <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("rule", "tenantId required"));
        }
        return tenantId;
    }

    private String requireAftersaleNo(String aftersaleNo) {
        if (aftersaleNo == null || aftersaleNo.isBlank()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", "aftersaleNo required"));
        }
        return aftersaleNo;
    }

    private void requireIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("rule", "idempotencyKey required"));
        }
    }
}
