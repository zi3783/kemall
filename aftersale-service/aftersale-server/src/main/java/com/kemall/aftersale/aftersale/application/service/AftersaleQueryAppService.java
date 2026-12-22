package com.kemall.aftersale.aftersale.application.service;

import com.kemall.aftersale.aftersale.controller.dto.AftersaleApplyResp;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleDetailResp;
import com.kemall.aftersale.aftersale.controller.dto.AftersalePageResp;
import com.kemall.aftersale.aftersale.controller.dto.ReturnShipmentResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleLogRepository;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.inspection.domain.model.AftersaleInspection;
import com.kemall.aftersale.inspection.domain.repository.InspectionRepository;
import com.kemall.aftersale.refund.domain.model.AftersaleRefundRecord;
import com.kemall.aftersale.refund.domain.repository.AftersaleRefundRepository;
import com.kemall.aftersale.shipment.domain.model.ReturnShipment;
import com.kemall.aftersale.shipment.domain.repository.ReturnShipmentRepository;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 售后查询应用服务（消费者端 / 店铺端共用）。
 *
 * <p>列表：createdAt 降序分页（含明细，页大小 ≤ 100）；详情：订单视图聚合
 * 退货包裹 / 验收记录（跨包裹轮次升序）/ 退款关联记录；日志：时间升序。
 * 消费者详情强校验归属（防越权枚举），店铺详情按店铺上下文定位。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleQueryAppService {

    /** 默认页大小 */
    private static final int DEFAULT_SIZE = 10;

    /** 页大小上限（批量约定 ≤ 100） */
    private static final int MAX_SIZE = 100;

    private final AftersaleOrderRepository orderRepository;

    private final AftersaleLogRepository logRepository;

    private final ReturnShipmentRepository shipmentRepository;

    private final InspectionRepository inspectionRepository;

    private final AftersaleRefundRepository refundRepository;

    private final AftersaleApplyTxService applyTxService;

    private final AftersaleReturnTxService returnTxService;

    /**
     * 消费者我的售后单分页（归属固定为当前用户）。
     */
    public AftersalePageResp myOrders(long tenantId, long userId, Integer status, Integer type,
                                      Integer page, Integer size) {
        return pageOf(tenantId, null, userId, status, type, page, size);
    }

    /**
     * 店铺售后单分页（店铺上下文固定）。
     */
    public AftersalePageResp shopOrders(long tenantId, long shopId, Integer status, Integer type,
                                        Integer page, Integer size) {
        return pageOf(tenantId, shopId, null, status, type, page, size);
    }

    /**
     * 售后单详情（聚合包裹 / 验收 / 退款记录）。
     *
     * @param requireUserId 非空时强校验归属（consumer 场景）
     */
    public AftersaleDetailResp detail(long tenantId, String aftersaleNo, Long requireUserId) {
        assertTenant(tenantId);
        AftersaleOrder order = orderRepository.findByAftersaleNo(tenantId, aftersaleNo)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", String.valueOf(aftersaleNo))));
        if (requireUserId != null && !order.getUserId().equals(requireUserId)) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_OWNERSHIP_INVALID,
                    Map.of("aftersaleNo", String.valueOf(aftersaleNo)));
        }

        // 包裹列表 + returnShipmentId → returnNo 映射（验收记录挂包裹单号）
        List<ReturnShipmentResp> shipments = new ArrayList<>();
        Map<Long, String> returnNoByShipmentId = new HashMap<>();
        for (ReturnShipment shipment : shipmentRepository.findByAftersale(
                tenantId, order.getShopId(), order.getId())) {
            shipments.add(returnTxService.toResp(shipment));
            returnNoByShipmentId.put(shipment.getId(), shipment.getReturnNo());
        }

        // 验收记录：跨包裹轮次升序
        List<AftersaleDetailResp.InspectionItem> inspections = new ArrayList<>();
        returnNoByShipmentId.keySet().stream().sorted().forEach(shipmentId -> {
            for (AftersaleInspection inspection : inspectionRepository.findByShipment(
                    tenantId, order.getShopId(), shipmentId)) {
                inspections.add(toInspectionItem(inspection,
                        returnNoByShipmentId.get(shipmentId)));
            }
        });

        // 退款关联记录
        List<AftersaleDetailResp.RefundItem> refundRecords = refundRepository
                .findByAftersale(tenantId, order.getShopId(), order.getId()).stream()
                .map(this::toRefundItem)
                .toList();

        return new AftersaleDetailResp(applyTxService.toResp(order), shipments,
                inspections, refundRecords);
    }

    /**
     * 售后单操作日志（时间升序）。
     */
    public List<AftersalePageResp.LogItem> logs(long tenantId, String aftersaleNo, Long requireUserId) {
        assertTenant(tenantId);
        AftersaleOrder order = orderRepository.findByAftersaleNo(tenantId, aftersaleNo)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", String.valueOf(aftersaleNo))));
        if (requireUserId != null && !order.getUserId().equals(requireUserId)) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_OWNERSHIP_INVALID,
                    Map.of("aftersaleNo", String.valueOf(aftersaleNo)));
        }
        return logRepository.findByAftersale(tenantId, order.getShopId(), order.getId()).stream()
                .map(this::toLogItem)
                .toList();
    }

    // ------------------------------------------------------------------
    // 内部构造
    // ------------------------------------------------------------------

    private AftersalePageResp pageOf(long tenantId, Long shopId, Long userId, Integer status,
                                     Integer type, Integer page, Integer size) {
        assertTenant(tenantId);
        int pageSize = size == null || size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        int pageNo = page == null || page <= 0 ? 1 : page;
        long offset = (long) (pageNo - 1) * pageSize;
        long total = orderRepository.count(tenantId, shopId, userId, status, type);
        List<AftersaleApplyResp> items = orderRepository.page(tenantId, shopId, userId, status,
                        type, offset, pageSize).stream()
                .map(applyTxService::toResp)
                .toList();
        return new AftersalePageResp(total, pageNo, pageSize, items);
    }

    /**
     * 租户入参校验：消费者令牌不携带租户上下文，tenantId 由调用方传入。
     */
    private void assertTenant(long tenantId) {
        if (tenantId <= 0) {
            throw new BusinessException(ErrorCodes.TENANT_REQUIRED);
        }
    }

    private AftersaleDetailResp.InspectionItem toInspectionItem(AftersaleInspection inspection,
                                                                String returnNo) {
        return new AftersaleDetailResp.InspectionItem(
                inspection.getId(),
                inspection.getReturnShipmentId(),
                returnNo,
                inspection.getInspectionRound(),
                inspection.getStatus() == null ? null : inspection.getStatus().code(),
                inspection.getRemark(),
                inspection.getInspectedAt(),
                inspection.getItems().stream()
                        .map(item -> new AftersaleDetailResp.InspectionQtyItem(
                                item.getAftersaleItemId(), item.getReceivedQty(),
                                item.getAcceptedQty(), item.getRejectedQty(),
                                item.getRejectReasonCode(), item.getRejectReason()))
                        .toList());
    }

    private AftersaleDetailResp.RefundItem toRefundItem(AftersaleRefundRecord record) {
        return new AftersaleDetailResp.RefundItem(
                record.getId(),
                record.getRefundNo(),
                record.getTradeRefundOrderId(),
                record.getRefundAmount(),
                record.getStatus() == null ? null : record.getStatus().code(),
                record.getFailureReason(),
                record.getCompletedAt(),
                record.getCreatedAt());
    }

    private AftersalePageResp.LogItem toLogItem(AftersaleLog log) {
        return new AftersalePageResp.LogItem(
                log.getId(),
                log.getFromStatus(),
                log.getToStatus(),
                log.getOperationType(),
                log.getOperatorType() == null ? null : log.getOperatorType().code(),
                log.getOperatorId(),
                log.getRemark(),
                log.getCreatedAt());
    }
}
