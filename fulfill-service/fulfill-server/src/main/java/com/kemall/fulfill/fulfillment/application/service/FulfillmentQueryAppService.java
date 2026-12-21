package com.kemall.fulfill.fulfillment.application.service;

import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.fulfill.fulfillment.controller.dto.FulfillmentDetailResp;
import com.kemall.fulfill.fulfillment.controller.dto.FulfillmentSummaryResp;
import com.kemall.fulfill.fulfillment.controller.dto.ShipmentResp;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrder;
import com.kemall.fulfill.fulfillment.domain.model.FulfillmentStatus;
import com.kemall.fulfill.fulfillment.domain.repository.FulfillmentOrderRepository;
import com.kemall.fulfill.fulfillment.domain.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 履约单查询应用服务（消费者端 / 店铺端）。
 *
 * <p>店铺端固定按 tenantId + shopId 双隔离；消费者端按 tenantId 隔离后再校验
 * 履约单归属（userId），跨用户不可见。</p>
 */
@Service
@RequiredArgsConstructor
public class FulfillmentQueryAppService {

    private final FulfillmentOrderRepository fulfillmentOrderRepository;

    private final ShipmentRepository shipmentRepository;

    /**
     * 消费者端：按交易订单号查询履约单（校验归属）。
     */
    public FulfillmentDetailResp consumerDetailByOrderNo(long tenantId, long userId, String orderNo) {
        FulfillmentOrder order = fulfillmentOrderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        requireOwnership(order, userId);
        return toDetail(order);
    }

    /**
     * 消费者端：按履约单号查询明细（校验归属）。
     */
    public FulfillmentDetailResp consumerDetail(long tenantId, long userId, String fulfillmentNo) {
        FulfillmentOrder order = fulfillmentOrderRepository.findByFulfillmentNo(tenantId, fulfillmentNo)
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_NOT_FOUND,
                        Map.of("fulfillmentNo", fulfillmentNo)));
        requireOwnership(order, userId);
        return toDetail(order);
    }

    /**
     * 店铺端：分页查询履约单（可按履约状态筛选，按创建倒序）。
     */
    public PageResult<FulfillmentSummaryResp> pageShopFulfillments(long tenantId, long shopId, Integer status,
                                                                   Integer pageNo, Integer pageSize) {
        if (status != null) {
            // 非法状态码直接拒绝，避免静默返回空列表
            FulfillmentStatus.fromCode(status);
        }
        PageQuery query = PageQuery.of(pageNo == null ? PageQuery.DEFAULT_PAGE : pageNo,
                pageSize == null ? PageQuery.DEFAULT_SIZE : pageSize);
        FulfillmentOrderRepository.PageSlice slice = fulfillmentOrderRepository.pageByShop(
                tenantId, shopId, status, query.page(), query.size());
        return PageResult.of(slice.orders().stream().map(FulfillmentSummaryResp::from).toList(),
                slice.total(), query.page(), query.size());
    }

    /**
     * 店铺端：履约单详情（tenant + shop 双隔离）。
     */
    public FulfillmentDetailResp shopDetail(long tenantId, long shopId, String fulfillmentNo) {
        FulfillmentOrder order = fulfillmentOrderRepository.findByFulfillmentNo(tenantId, shopId, fulfillmentNo)
                .orElseThrow(() -> new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_NOT_FOUND,
                        Map.of("fulfillmentNo", fulfillmentNo)));
        return toDetail(order);
    }

    /**
     * 详情装配：履约单 + 明细 + 收货地址快照 + 已创建包裹。
     *
     * <p>明细补充「已分配给 20 待发货包裹」的占用数量，便于店铺判断剩余可发货数量。</p>
     */
    private FulfillmentDetailResp toDetail(FulfillmentOrder order) {
        if (order.getItems() != null) {
            Map<Long, Long> reserved = shipmentRepository.reservedQuantities(
                    order.getTenantId(), order.getShopId(), order.getId());
            for (var item : order.getItems()) {
                item.setReservedQuantity(reserved.getOrDefault(item.getId(), 0L));
            }
        }
        FulfillmentDetailResp resp = FulfillmentDetailResp.from(order);
        resp.setShipments(shipmentRepository.findByFulfillmentOrderId(order.getTenantId(), order.getShopId(),
                        order.getId()).stream().map(ShipmentResp::from).toList());
        return resp;
    }

    private void requireOwnership(FulfillmentOrder order, long userId) {
        if (!Long.valueOf(userId).equals(order.getUserId())) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_OWNERSHIP_INVALID,
                    Map.of("fulfillmentNo", order.getFulfillmentNo()));
        }
    }
}
