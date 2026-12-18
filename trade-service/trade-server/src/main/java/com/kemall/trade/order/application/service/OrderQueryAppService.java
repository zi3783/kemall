package com.kemall.trade.order.application.service;

import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.trade.order.controller.dto.OrderDetailResp;
import com.kemall.trade.order.controller.dto.OrderGroupDetailResp;
import com.kemall.trade.order.controller.dto.OrderGroupResp;
import com.kemall.trade.order.controller.dto.OrderSummaryResp;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.model.OrderStatus;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.ordergroup.domain.exception.OrderGroupBusinessException;
import com.kemall.trade.ordergroup.domain.exception.OrderGroupErrorCode;
import com.kemall.trade.ordergroup.domain.model.TradeOrderGroup;
import com.kemall.trade.ordergroup.domain.repository.OrderGroupRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 订单查询应用服务（消费者端按 userId、店铺端按 shopId 严格隔离）。
 */
@Service
@RequiredArgsConstructor
public class OrderQueryAppService {

    /** 店铺端筛选：待发货 */
    public static final String FILTER_PENDING_SHIPMENT = "PENDING_SHIPMENT";

    /** 店铺端筛选：已发货 */
    public static final String FILTER_SHIPPED = "SHIPPED";

    /** 店铺端筛选：已完成 */
    public static final String FILTER_COMPLETED = "COMPLETED";

    /** 店铺端筛选：取消中 */
    public static final String FILTER_CANCELLING = "CANCELLING";

    private final OrderRepository orderRepository;

    private final OrderGroupRepository orderGroupRepository;

    // ------------------------------------------------------------------
    // 消费者端
    // ------------------------------------------------------------------

    public PageResult<OrderSummaryResp> pageConsumerOrders(long tenantId, long userId, Integer status,
                                                           Integer page, Integer size,
                                                           LocalDateTime createdFrom, LocalDateTime createdTo) {
        PageQuery query = PageQuery.of(page == null ? PageQuery.DEFAULT_PAGE : page,
                size == null ? PageQuery.DEFAULT_SIZE : size);
        OrderRepository.PageSlice slice = orderRepository.page(
                new OrderRepository.QueryCriteria(tenantId, userId, null,
                        status == null ? null : List.of(status), null, createdFrom, createdTo),
                query.page(), query.size());
        return PageResult.of(slice.orders().stream().map(OrderSummaryResp::from).toList(),
                slice.total(), query.page(), query.size());
    }

    public OrderDetailResp consumerOrderDetail(long tenantId, long userId, String orderNo) {
        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        assertOwner(order, userId);
        return OrderDetailResp.from(order);
    }

    public PageResult<OrderGroupResp> pageConsumerGroups(long tenantId, long userId,
                                                         Integer page, Integer size) {
        PageQuery query = PageQuery.of(page == null ? PageQuery.DEFAULT_PAGE : page,
                size == null ? PageQuery.DEFAULT_SIZE : size);
        OrderGroupRepository.PageSlice slice = orderGroupRepository.pageByUser(
                tenantId, userId, query.page(), query.size());
        return PageResult.of(slice.groups().stream().map(OrderGroupResp::from).toList(),
                slice.total(), query.page(), query.size());
    }

    public OrderGroupDetailResp consumerGroupDetail(long tenantId, long userId, String groupNo) {
        TradeOrderGroup group = orderGroupRepository.findByGroupNo(tenantId, groupNo)
                .orElseThrow(() -> new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_NOT_FOUND,
                        Map.of("groupNo", groupNo)));
        if (!Long.valueOf(userId).equals(group.getUserId())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("groupNo", groupNo));
        }
        List<OrderSummaryResp> orders = orderRepository.findByGroupId(tenantId, group.getId())
                .stream().map(OrderSummaryResp::from).toList();
        return OrderGroupDetailResp.builder()
                .group(OrderGroupResp.from(group))
                .orders(orders)
                .build();
    }

    // ------------------------------------------------------------------
    // 店铺端
    // ------------------------------------------------------------------

    /**
     * 店铺端订单分页：支持待发货/已发货/已完成/取消中筛选。
     */
    public PageResult<OrderSummaryResp> pageShopOrders(long tenantId, long shopId, String filter,
                                                       Integer page, Integer size) {
        PageQuery query = PageQuery.of(page == null ? PageQuery.DEFAULT_PAGE : page,
                size == null ? PageQuery.DEFAULT_SIZE : size);
        List<Integer> statuses = null;
        Integer fulfillmentStatus = null;
        if (filter != null) {
            switch (filter) {
                case FILTER_PENDING_SHIPMENT -> statuses = List.of(OrderStatus.PAID.code());
                case FILTER_SHIPPED -> {
                    statuses = List.of(OrderStatus.FULFILLING.code());
                    fulfillmentStatus = 2;
                }
                case FILTER_COMPLETED -> statuses = List.of(OrderStatus.COMPLETED.code());
                case FILTER_CANCELLING -> statuses = List.of(OrderStatus.CANCELLING.code());
                default -> statuses = null;
            }
        }
        OrderRepository.PageSlice slice = orderRepository.page(
                new OrderRepository.QueryCriteria(tenantId, null, shopId,
                        statuses, fulfillmentStatus, null, null),
                query.page(), query.size());
        return PageResult.of(slice.orders().stream().map(OrderSummaryResp::from).toList(),
                slice.total(), query.page(), query.size());
    }

    public OrderDetailResp shopOrderDetail(long tenantId, long shopId, String orderNo) {
        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (!Long.valueOf(shopId).equals(order.getShopId())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("orderNo", orderNo));
        }
        return OrderDetailResp.from(order);
    }

    private static void assertOwner(TradeOrder order, long userId) {
        if (!Long.valueOf(userId).equals(order.getUserId())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("orderNo", String.valueOf(order.getOrderNo())));
        }
    }
}
