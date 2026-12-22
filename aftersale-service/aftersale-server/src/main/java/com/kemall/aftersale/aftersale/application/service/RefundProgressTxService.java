package com.kemall.aftersale.aftersale.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleStatus;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleLogRepository;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.aftersale.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.aftersale.outbox.domain.model.OutboxMessage;
import com.kemall.aftersale.outbox.domain.repository.OutboxRepository;
import com.kemall.aftersale.refund.domain.model.AftersaleRefundRecord;
import com.kemall.aftersale.refund.domain.model.RefundRecordStatus;
import com.kemall.aftersale.refund.domain.repository.AftersaleRefundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 退款进度推进本地事务（Trade 退款状态事件驱动 / 同步成功分支共用）。
 *
 * <p>加锁顺序：主单+明细行锁 → 退款记录更新。事件重放幂等：记录已达目标状态
 * 时静默跳过（Kafka at-least-once + 状态单调推进兜底）。</p>
 *
 * <p>成功：明细 refunding → refunded，全退完（全部明细 refunded ≥ approved）时
 * 主单 90→110 完成并发布 REFUND_SUCCEEDED / COMPLETED 事件；失败/关闭：
 * 明细 refunding 回滚、主单 90→80 处理中（可重新发起退款编排）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundProgressTxService {

    private final AftersaleOrderRepository orderRepository;

    private final AftersaleLogRepository logRepository;

    private final AftersaleRefundRepository refundRepository;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final ObjectMapper objectMapper;

    /**
     * 退款成功推进（本地事务）。
     *
     * @return true = 本轮有实质推进；false = 记录不存在（非本服务退款单）或已推进（幂等静默）
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean onRefundSuccess(long tenantId, String refundNo) {
        LocalDateTime now = LocalDateTime.now();
        AftersaleRefundRecord record = locate(tenantId, refundNo);
        if (record == null || record.getStatus() == RefundRecordStatus.SUCCESS) {
            return false;
        }
        // 主单+明细行锁（固定顺序）
        AftersaleOrder order = lockOrder(tenantId, record);
        record.setStatus(RefundRecordStatus.SUCCESS);
        record.setFailureReason(null);
        record.setCompletedAt(now);
        refundRepository.update(record);

        // 主单处于退款中才推进明细（状态已终态/回退时仅收敛记录状态）
        if (order.getStatus() == AftersaleStatus.REFUNDING) {
            order.markRefunded(refundQtyByItemId(record), refundAmountByItemId(record));
            orderRepository.update(order);
        }

        // 每笔退款成功一个 REFUND_SUCCEEDED 事件
        outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_REFUND_SUCCEEDED,
                OutboxMessage.EVENT_ID_PREFIX_REFUND_SUCCEEDED + order.getAftersaleNo()
                        + ":" + record.getRefundNo(),
                tenantId, order.getShopId(), order.getId(), order.getAftersaleNo(),
                toJson(refundSucceededPayload(order, record))));

        // 全退完（全部明细 refunded ≥ approved）→ 110 完成 + COMPLETED 事件
        if (order.getStatus() == AftersaleStatus.REFUNDING && allRefunded(order)) {
            int fromStatus = order.getStatus().code();
            order.transitionTo(AftersaleStatus.COMPLETED, now);
            orderRepository.update(order);
            outboxRepository.save(OutboxMessage.of(OutboxMessage.EVENT_AFTERSALE_COMPLETED,
                    OutboxMessage.EVENT_ID_PREFIX_COMPLETED + order.getAftersaleNo(),
                    tenantId, order.getShopId(), order.getId(), order.getAftersaleNo(),
                    toJson(completedPayload(order))));
            logRepository.save(AftersaleLog.of(IdWorker.getId(), tenantId, order.getShopId(),
                    order.getId(), fromStatus, AftersaleStatus.COMPLETED.code(),
                    AftersaleOperation.TYPE_START_REFUND, OperatorType.SYSTEM, null,
                    "退款单 " + record.getRefundNo() + " 成功，售后单全部退款完成", now));
        }
        log.info("[AFTERSALE][REFUND] 退款成功 aftersaleNo={} refundNo={} orderStatus={}",
                order.getAftersaleNo(), refundNo, order.getStatus().code());
        outboxImmediateTrigger.trigger();
        return true;
    }

    /**
     * 退款失败/关闭回滚（本地事务）：明细处理中数量回滚，主单 90→80 处理中。
     *
     * @return true = 本轮有实质推进；false = 记录不存在或已按目标终态收敛（幂等静默）
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean onRefundFailed(long tenantId, String refundNo, String failureReason,
                                  RefundRecordStatus targetStatus) {
        LocalDateTime now = LocalDateTime.now();
        AftersaleRefundRecord record = locate(tenantId, refundNo);
        if (record == null || record.getStatus().isFinal()) {
            return false;
        }
        AftersaleOrder order = lockOrder(tenantId, record);
        record.setStatus(targetStatus);
        record.setFailureReason(truncate(failureReason));
        record.setCompletedAt(now);
        refundRepository.update(record);

        if (order.getStatus() == AftersaleStatus.REFUNDING) {
            int fromStatus = order.getStatus().code();
            order.rollbackRefund(refundQtyByItemId(record), refundAmountByItemId(record));
            // 90 退款中 → 80 处理中（可重新发起退款编排）
            order.transitionTo(AftersaleStatus.PROCESSING, now);
            orderRepository.update(order);
            logRepository.save(AftersaleLog.of(IdWorker.getId(), tenantId, order.getShopId(),
                    order.getId(), fromStatus, AftersaleStatus.PROCESSING.code(),
                    AftersaleOperation.TYPE_START_REFUND, OperatorType.SYSTEM, null,
                    "退款单 " + record.getRefundNo() + " "
                            + (targetStatus == RefundRecordStatus.CLOSED ? "已关闭" : "失败")
                            + "，已回滚待重新发起", now));
        }
        log.info("[AFTERSALE][REFUND] 退款未成功回滚 aftersaleNo={} refundNo={} status={} orderStatus={}",
                order.getAftersaleNo(), refundNo, targetStatus.code(), order.getStatus().code());
        outboxImmediateTrigger.trigger();
        return true;
    }

    // ------------------------------------------------------------------
    // 定位与汇总
    // ------------------------------------------------------------------

    /**
     * 按退款单号定位记录（跨店铺，事件无店铺上下文）。
     */
    private AftersaleRefundRecord locate(long tenantId, String refundNo) {
        return refundRepository.findByRefundNo(tenantId, refundNo).orElse(null);
    }

    /**
     * 主单+明细行锁（固定顺序：主单 → 明细 → 退款记录）。
     */
    private AftersaleOrder lockOrder(long tenantId, AftersaleRefundRecord record) {
        return orderRepository.findByIdForUpdate(tenantId, record.getShopId(), record.getAftersaleId())
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("refundNo", String.valueOf(record.getRefundNo()))));
    }

    private Map<Long, Long> refundQtyByItemId(AftersaleRefundRecord record) {
        Map<Long, Long> qty = new HashMap<>();
        record.getItems().forEach(item -> qty.merge(item.getAftersaleItemId(),
                item.getRefundQty() == null ? 0L : item.getRefundQty(), Long::sum));
        return qty;
    }

    private Map<Long, Long> refundAmountByItemId(AftersaleRefundRecord record) {
        Map<Long, Long> amount = new HashMap<>();
        record.getItems().forEach(item -> amount.merge(item.getAftersaleItemId(),
                item.getRefundAmount() == null ? 0L : item.getRefundAmount(), Long::sum));
        return amount;
    }

    /**
     * 全退完判定：全部明细 refunded ≥ approved（审核通过部分全部到账）。
     */
    private boolean allRefunded(AftersaleOrder order) {
        return order.getItems().stream().allMatch(item ->
                nz(item.getRefundedQty()) >= nz(item.getApprovedQty())
                        && nz(item.getRefundedAmount()) >= nz(item.getApprovedAmount()));
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }

    private String truncate(String message) {
        if (message == null || message.length() <= 500) {
            return message;
        }
        return message.substring(0, 500);
    }

    // ------------------------------------------------------------------
    // 载荷
    // ------------------------------------------------------------------

    private Map<String, Object> refundSucceededPayload(AftersaleOrder order, AftersaleRefundRecord record) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("orderNo", order.getOrderNo());
        data.put("shopId", order.getShopId());
        data.put("userId", order.getUserId());
        data.put("refundNo", record.getRefundNo());
        data.put("refundAmount", record.getRefundAmount());
        data.put("aftersaleStatus", order.getStatus().code());
        return data;
    }

    private Map<String, Object> completedPayload(AftersaleOrder order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aftersaleNo", order.getAftersaleNo());
        data.put("orderNo", order.getOrderNo());
        data.put("userId", order.getUserId());
        data.put("shopId", order.getShopId());
        data.put("aftersaleStatus", order.getStatus().code());
        data.put("refundedAmount", order.getRefundedAmount());
        data.put("completedAt", order.getCompletedAt() == null
                ? null : order.getCompletedAt().toString());
        return data;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "payload serialize failed"));
        }
    }
}
