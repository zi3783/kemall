package com.kemall.trade.order.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.cart.api.dto.cartcheckout.CheckoutGroupInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutLineInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewInfo;
import com.kemall.common.security.context.UserContext;
import com.kemall.product.api.rpc.ProductSkuSnapshotRpcInfo;
import com.kemall.trade.operation.domain.exception.OperationBusinessException;
import com.kemall.trade.operation.domain.exception.OperationErrorCode;
import com.kemall.trade.operation.domain.model.OrderOperation;
import com.kemall.trade.operation.domain.model.OrderOperationType;
import com.kemall.trade.operation.domain.model.ReplayDecision;
import com.kemall.trade.operation.domain.repository.OrderOperationRepository;
import com.kemall.trade.operation.domain.service.OperationIdempotencyDomainService;
import com.kemall.trade.order.application.dto.CreateOrderCommand;
import com.kemall.trade.order.application.dto.CreateOrderResult;
import com.kemall.trade.order.application.dto.OrderDraft;
import com.kemall.trade.order.application.dto.ReceiverInfo;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.CartCheckoutGateway;
import com.kemall.trade.order.domain.gateway.MarketingBenefitGateway;
import com.kemall.trade.order.domain.model.OrderAmount;
import com.kemall.trade.order.domain.model.OrderDiscount;
import com.kemall.trade.order.domain.model.OrderReceiver;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.model.TradeOrderItem;
import com.kemall.trade.order.domain.model.marketing.MarketingCalculation;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.ordergroup.domain.model.TradeOrderGroup;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 下单应用服务（订单创建用例编排）。
 *
 * <p>下单<b>不做营销试算</b>：结算接口已完成试算并预生成订单号，本服务只查询
 * 试算结果（{@code calculationNo}），完成校验、明细优惠落账，再进入
 * {@link GlobalOrderCreateExecutor} 的 Seata TCC 全局事务（营销权益锁定 + 库存冻结 + 订单落库）。</p>
 *
 * <p>Step 0（只读，无全局事务）：购物车结算预览 → 查询营销试算 → 校验矩阵（归属/状态/过期/分组与金额一致/单号未占用）
 * → SKU 快照 → 按店铺建单（复用试算单号与优惠）；
 * Step 1：全局事务（营销权益锁定 TCC Try → 库存冻结 → 订单落库）。</p>
 */
@Service
@RequiredArgsConstructor
public class OrderCreateAppService {

    private static final String DISCOUNT_NAME_ACTIVITY = "营销活动优惠";

    private static final String DISCOUNT_NAME_COUPON = "优惠券优惠";

    private final CartCheckoutGateway cartCheckoutGateway;

    private final CheckoutGroupSupport checkoutGroupSupport;

    private final MarketingBenefitGateway marketingBenefitGateway;

    private final OrderOperationRepository operationRepository;

    private final OrderRepository orderRepository;

    private final GlobalOrderCreateExecutor globalOrderCreateExecutor;

    @Value("${trace.order.payment-timeout-minutes:30}")
    private int paymentTimeoutMinutes;

    /**
     * 创建订单（单店铺 → 独立订单；多店铺 → 订单组），订单号与优惠来自结算试算快照。
     */
    public CreateOrderResult createOrder(CreateOrderCommand command) {
        Long userId = command.getUserId() != null ? command.getUserId()
                : UserContext.required().getUserId();
        String idempotencyKey = command.getIdempotencyKey();
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID,
                    Map.of("rule", "Idempotency-Key required"));
        }
        if (command.getCalculationNo() == null || command.getCalculationNo().isBlank()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_REQUIRED,
                    Map.of("field", "calculationNo"));
        }

        // ---------- Step 0-1：购物车结算数据（只读） ----------
        CheckoutPreviewInfo preview = cartCheckoutGateway.preview(userId,
                command.getShopId(), command.getCurrency());
        if (preview.getInvalidItems() != null && !preview.getInvalidItems().isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_INVALID_ITEM,
                    Map.of("count", preview.getInvalidItems().size()));
        }
        List<CheckoutGroupInfo> groups = checkoutGroupSupport.selectGroups(preview, command.getShopId());
        if (groups.isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_CART_EMPTY);
        }
        String currency = checkoutGroupSupport.resolveCurrency(groups);
        long tenantId = groups.get(0).getTenantId();

        // ---------- Step 0-2：查询结算试算结果（下单不做试算） ----------
        MarketingCalculation calculation = marketingBenefitGateway
                .getByCalculationNo(command.getCalculationNo().trim());
        assertSettlementUsable(calculation, groups);

        boolean asGroup = isGroupSettlement(calculation);
        if (command.isForceGroup() && !asGroup) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                    Map.of("rule", "结算结果与下单方式不一致，请重新结算"));
        }

        // ---------- 请求级幂等预检（订单号来自快照，跨重试稳定） ----------
        String requestHash = OperationIdempotencyDomainService.hashRequest(
                OperationIdempotencyDomainService.normalizeRequest(command));
        OrderOperationType requestType = asGroup
                ? OrderOperationType.CREATE_ORDER_GROUP : OrderOperationType.CREATE_ORDER;
        String requestIdemKey = asGroup ? idempotencyKey
                : idempotencyKey + ":" + calculation.subOrders().get(0).orderNo();
        ReplayDecision decision = OperationIdempotencyDomainService.decideReplay(
                operationRepository.findByIdempotencyKey(tenantId, requestType, requestIdemKey)
                        .orElse(null), requestHash);
        switch (decision) {
            case RETURN_SUCCESS_RESULT -> {
                return replayResult(tenantId,
                        operationRepository.findByIdempotencyKey(tenantId, requestType, requestIdemKey)
                                .orElseThrow());
            }
            case THROW_RECORDED_REJECTION ->
                    throw new OperationBusinessException(OperationErrorCode.OPERATION_REJECTED_DUPLICATE);
            case THROW_MANUAL_REQUIRED ->
                    throw new OperationBusinessException(OperationErrorCode.OPERATION_MANUAL_REQUIRED);
            default -> {
                // EXECUTE_NEW / RETRY_EXECUTION：以同一幂等身份进入全局事务
            }
        }

        // ---------- 试算单号占用检查（一张试算只能下一单） ----------
        List<String> orderNos = calculation.subOrders().stream()
                .map(MarketingCalculation.SubOrder::orderNo).toList();
        if (!orderRepository.findByOrderNos(tenantId, orderNos).isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_CONSUMED,
                    Map.of("calculationNo", calculation.calculationNo()));
        }

        // ---------- Step 0-3：按店铺建单（复用试算单号与优惠） ----------
        List<Long> skuIds = groups.stream()
                .flatMap(g -> g.getLines() == null ? java.util.stream.Stream.<CheckoutLineInfo>empty()
                        : g.getLines().stream())
                .map(CheckoutLineInfo::getSkuId)
                .toList();
        Map<Long, ProductSkuSnapshotRpcInfo> snapshots = checkoutGroupSupport.loadSnapshots(skuIds);
        Map<Long, MarketingCalculation.SubOrder> subOrderByShop = new HashMap<>(calculation.subOrders().size() * 2);
        calculation.subOrders().forEach(subOrder -> subOrderByShop.put(subOrder.shopId(), subOrder));

        LocalDateTime paymentDeadline = LocalDateTime.now().plusMinutes(paymentTimeoutMinutes);
        Long groupId = asGroup ? IdWorker.getId() : null;
        String groupNo = asGroup ? calculation.orderGroupNo() : null;
        List<TradeOrder> orders = new ArrayList<>(groups.size());
        List<OrderReceiver> receivers = new ArrayList<>(groups.size());
        for (CheckoutGroupInfo group : groups) {
            MarketingCalculation.SubOrder subOrder = subOrderByShop.get(group.getShopId());
            if (subOrder == null) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                        Map.of("rule", "试算结果缺少店铺分组", "shopId", group.getShopId()));
            }
            TradeOrder order = buildOrder(tenantId, userId, group, subOrder, groupId,
                    currency, paymentDeadline, snapshots);
            orders.add(order);
            receivers.add(buildReceiver(tenantId, command.getReceiver(), order));
        }

        TradeOrderGroup orderGroup = asGroup
                ? TradeOrderGroup.create(groupId, tenantId, userId, groupNo, currency, orders.size())
                : null;

        // ---------- Step 1：TCC 全局事务 ----------
        OrderDraft draft = OrderDraft.builder()
                .tenantId(tenantId)
                .userId(userId)
                .currency(currency)
                .group(orderGroup)
                .orders(orders)
                .receivers(receivers)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .calculationNo(calculation.calculationNo())
                .build();
        globalOrderCreateExecutor.execute(draft);
        return toResult(draft);
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /**
     * 结算结果可用性校验：状态、过期时间、分组数量与店铺集合。
     */
    private void assertSettlementUsable(MarketingCalculation calculation, List<CheckoutGroupInfo> groups) {
        if (!calculation.isPreview()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                    Map.of("rule", "结算结果状态不可用", "status", calculation.status()));
        }
        if (calculation.isExpired(LocalDateTime.now())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                    Map.of("rule", "结算结果已过期", "expiredAt", String.valueOf(calculation.expiredAt())));
        }
        if (calculation.subOrders() == null || calculation.subOrders().size() != groups.size()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                    Map.of("rule", "结算结果店铺分组与购物车不一致，请重新结算",
                            "expected", groups.size(),
                            "actual", calculation.subOrders() == null ? 0 : calculation.subOrders().size()));
        }
        Map<Long, CheckoutGroupInfo> groupByShop = new HashMap<>(groups.size() * 2);
        groups.forEach(group -> groupByShop.put(group.getShopId(), group));
        for (MarketingCalculation.SubOrder subOrder : calculation.subOrders()) {
            CheckoutGroupInfo group = groupByShop.get(subOrder.shopId());
            if (group == null) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                        Map.of("rule", "结算结果包含购物车不存在或未勾选的店铺，请重新结算",
                                "shopId", subOrder.shopId()));
            }
            int lineCount = group.getLines() == null ? 0 : group.getLines().size();
            int snapshotLineCount = subOrder.lines() == null ? 0 : subOrder.lines().size();
            if (lineCount != snapshotLineCount) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                        Map.of("rule", "结算结果商品行与购物车不一致，请重新结算",
                                "shopId", subOrder.shopId(), "expected", lineCount,
                                "actual", snapshotLineCount));
            }
        }
    }

    /**
     * 是否订单组结算：组号不等于任何子订单号即为订单组。
     */
    private boolean isGroupSettlement(MarketingCalculation calculation) {
        String orderGroupNo = calculation.orderGroupNo();
        return orderGroupNo != null && calculation.subOrders().stream()
                .noneMatch(subOrder -> orderGroupNo.equals(subOrder.orderNo()));
    }

    /**
     * 按店铺建单：订单号、明细优惠、优惠分摊全部取自结算试算快照。
     */
    private TradeOrder buildOrder(long tenantId, long userId, CheckoutGroupInfo group,
                                  MarketingCalculation.SubOrder subOrder, Long groupId,
                                  String currency, LocalDateTime paymentDeadline,
                                  Map<Long, ProductSkuSnapshotRpcInfo> snapshots) {
        Long orderId = IdWorker.getId();
        TradeOrder order = TradeOrder.create(orderId, tenantId, group.getShopId(), userId,
                groupId, subOrder.orderNo(), currency, paymentDeadline);

        Map<Long, MarketingCalculation.Line> lineBySku = new HashMap<>();
        if (subOrder.lines() != null) {
            subOrder.lines().forEach(line -> lineBySku.put(line.skuId(), line));
        }

        long expectedDiscount = 0L;
        for (CheckoutLineInfo line : group.getLines()) {
            ProductSkuSnapshotRpcInfo snapshot = snapshots.get(line.getSkuId());
            checkoutGroupSupport.assertSkuSellable(snapshot, tenantId, group.getShopId(), line.getSkuId(),
                    ProductSkuSnapshotRpcInfo.SALE_MODE_NORMAL);
            long unitPrice = snapshot.getSalePrice() == null ? 0L : snapshot.getSalePrice();
            long quantity = line.getQuantity() == null ? 0 : line.getQuantity();
            MarketingCalculation.Line calcLine = lineBySku.get(line.getSkuId());
            if (calcLine == null) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                        Map.of("rule", "结算结果缺少商品行，请重新结算",
                                "skuId", String.valueOf(line.getSkuId())));
            }
            if (calcLine.originalAmount() != unitPrice * quantity) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                        Map.of("rule", "商品价格或数量已变化，请重新结算",
                                "skuId", String.valueOf(line.getSkuId()),
                                "expected", calcLine.originalAmount(), "actual", unitPrice * quantity));
            }
            long lineDiscount = calcLine.totalDiscount();
            expectedDiscount += lineDiscount;
            TradeOrderItem item = TradeOrderItem.create(IdWorker.getId(), tenantId, group.getShopId(),
                    orderId, snapshot.getSpuId(), line.getSkuId(),
                    snapshot.getSpuName(), snapshot.getSkuName(), snapshot.getSpecJson(),
                    snapshot.getMainImage(), quantity, unitPrice, lineDiscount);
            order.attachItem(item);
        }

        if (expectedDiscount != subOrder.totalDiscount()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                    Map.of("rule", "明细优惠合计与子订单优惠不一致", "orderNo", subOrder.orderNo(),
                            "expected", expectedDiscount, "actual", subOrder.totalDiscount()));
        }
        attachDiscounts(order, subOrder);

        OrderAmount amount = order.getAmount();
        if (amount.totalAmount() != subOrder.originalAmount()
                || amount.payableAmount() != subOrder.payableAmount()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                    Map.of("rule", "订单金额与结算试算不一致", "orderNo", subOrder.orderNo(),
                            "totalExpected", subOrder.originalAmount(), "totalActual", amount.totalAmount(),
                            "payableExpected", subOrder.payableAmount(), "payableActual", amount.payableAmount()));
        }
        return order;
    }

    /**
     * 优惠分摊记录（order_discount）：活动/券各一条，金额取自试算 usages。
     */
    private void attachDiscounts(TradeOrder order, MarketingCalculation.SubOrder subOrder) {
        if (subOrder.usages() == null) {
            return;
        }
        for (MarketingCalculation.Usage usage : subOrder.usages()) {
            if (usage.discountAmount() <= 0) {
                continue;
            }
            boolean coupon = usage.promotionType() == MarketingCalculation.Usage.TYPE_COUPON;
            order.attachDiscount(OrderDiscount.create(IdWorker.getId(), order.getTenantId(), order.getShopId(),
                    order.getId(), null, usage.promotionType(),
                    coupon ? null : usage.promotionId(),
                    coupon ? usage.promotionId() : null,
                    coupon ? DISCOUNT_NAME_COUPON : DISCOUNT_NAME_ACTIVITY,
                    usage.discountAmount(), null));
        }
    }

    /**
     * 构造订单收货地址快照（必填，缺失直接拒绝；同一请求的全部子订单共用一份地址）。
     */
    private OrderReceiver buildReceiver(long tenantId, ReceiverInfo info, TradeOrder order) {
        if (info == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_RECEIVER_REQUIRED,
                    Map.of("field", "receiver"));
        }
        return OrderReceiver.create(IdWorker.getId(), tenantId, order.getShopId(), order.getId(),
                info.getReceiverName(), info.getReceiverPhone(), info.getCountry(), info.getState(),
                info.getCity(), info.getDistrict(), info.getAddress(), info.getPostalCode());
    }

    /**
     * 幂等重放：从既有成功操作记录的 resultMessage（订单号清单）还原结果。
     */
    private CreateOrderResult replayResult(long tenantId, OrderOperation existing) {
        List<String> orderNos = Arrays.asList(existing.getResultMessage().split(","));
        List<TradeOrder> orders = orderRepository.findByOrderNos(tenantId, orderNos);
        long payable = orders.stream().mapToLong(o -> o.getAmount().payableAmount()).sum();
        return CreateOrderResult.builder()
                .groupNo(existing.getOrderGroupId() == null ? null : existing.getResultCode())
                .orderNos(orderNos)
                .currency(orders.isEmpty() ? null : orders.get(0).getCurrency())
                .payableAmount(payable)
                .paymentDeadline(orders.isEmpty() ? null : orders.get(0).getPaymentDeadline())
                .build();
    }

    private CreateOrderResult toResult(OrderDraft draft) {
        long payable = draft.getOrders().stream()
                .map(TradeOrder::getAmount).mapToLong(OrderAmount::payableAmount).sum();
        return CreateOrderResult.builder()
                .groupNo(draft.getGroup() == null ? null : draft.getGroup().getGroupNo())
                .orderNos(draft.getOrders().stream().map(TradeOrder::getOrderNo).toList())
                .currency(draft.getCurrency())
                .payableAmount(payable)
                .paymentDeadline(draft.getOrders().get(0).getPaymentDeadline())
                .build();
    }
}
