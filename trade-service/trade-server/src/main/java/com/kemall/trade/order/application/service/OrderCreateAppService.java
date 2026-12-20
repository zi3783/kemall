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
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.CartCheckoutGateway;
import com.kemall.trade.order.domain.gateway.ProductCatalogGateway;
import com.kemall.trade.order.domain.model.OrderAmount;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.model.TradeOrderItem;
import com.kemall.trade.order.application.dto.ReceiverInfo;
import com.kemall.trade.order.domain.model.OrderReceiver;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.ordergroup.domain.model.TradeOrderGroup;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 下单应用服务（订单创建用例编排）。
 *
 * <p>Step 0（只读，无全局事务）：购物车结算预览 → SKU 快照 → 金额计算 →
 * 按店铺拆分 → 单号预生成 → 请求级幂等预检；
 * Step 1：{@link GlobalOrderCreateExecutor} 开启 Seata TCC 全局事务完成
 * 库存冻结 + 订单落库 + Confirm/Cancel。</p>
 */
@Service
@RequiredArgsConstructor
public class OrderCreateAppService {

    private final CartCheckoutGateway cartCheckoutGateway;

    private final ProductCatalogGateway productCatalogGateway;

    private final OrderOperationRepository operationRepository;

    private final OrderRepository orderRepository;

    private final GlobalOrderCreateExecutor globalOrderCreateExecutor;

    @Value("${trace.order.payment-timeout-minutes:30}")
    private int paymentTimeoutMinutes;

    /**
     * 创建订单（单店铺 → 独立订单；多店铺或 forceGroup → 订单组）。
     */
    public CreateOrderResult createOrder(CreateOrderCommand command) {
        Long userId = command.getUserId() != null ? command.getUserId()
                : UserContext.required().getUserId();
        String idempotencyKey = command.getIdempotencyKey();
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID,
                    Map.of("rule", "Idempotency-Key required"));
        }

        // ---------- Step 0：数据准备（只读 RPC，无全局事务） ----------
        CheckoutPreviewInfo preview = cartCheckoutGateway.preview(userId,
                command.getShopId(), command.getCurrency());
        if (preview.getInvalidItems() != null && !preview.getInvalidItems().isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_INVALID_ITEM,
                    Map.of("count", preview.getInvalidItems().size()));
        }
        List<CheckoutGroupInfo> groups = selectGroups(preview, command.getShopId());
        if (groups.isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_CART_EMPTY);
        }
        String currency = resolveCurrency(groups);

        List<CheckoutLineInfo> allLines = groups.stream()
                .flatMap(g -> g.getLines().stream()).toList();
        Map<Long, ProductSkuSnapshotRpcInfo> snapshots = productCatalogGateway.batchGetSkuSnapshots(
                allLines.stream().map(CheckoutLineInfo::getSkuId).toList());

        LocalDateTime paymentDeadline = LocalDateTime.now().plusMinutes(paymentTimeoutMinutes);
        Long tenantId = groups.get(0).getTenantId();

        // 按店铺拆分构造子订单（shopId 升序）
        List<TradeOrder> orders = new ArrayList<>();
        List<OrderReceiver> receivers = new ArrayList<>();
        List<CheckoutGroupInfo> sortedGroups = groups.stream()
                .sorted(Comparator.comparing(CheckoutGroupInfo::getShopId)).toList();
        boolean asGroup = command.isForceGroup() || sortedGroups.size() > 1;
        String groupNo = asGroup ? "TG" + IdWorker.getId() : null;
        Long groupId = asGroup ? IdWorker.getId() : null;
        for (CheckoutGroupInfo group : sortedGroups) {
            TradeOrder order = buildOrder(tenantId, userId, group, groupId, currency, paymentDeadline, snapshots);
            orders.add(order);
            receivers.add(buildReceiver(tenantId, command.getReceiver(), order));
        }

        TradeOrderGroup orderGroup = asGroup
                ? TradeOrderGroup.create(groupId, tenantId, userId, groupNo, currency, orders.size())
                : null;

        // ---------- 请求级幂等预检 ----------
        String requestHash = OperationIdempotencyDomainService.hashRequest(
                OperationIdempotencyDomainService.normalizeRequest(command));
        OrderOperationType requestType = asGroup
                ? OrderOperationType.CREATE_ORDER_GROUP : OrderOperationType.CREATE_ORDER;
        String requestIdemKey = asGroup ? idempotencyKey
                : idempotencyKey + ":" + orders.get(0).getOrderNo();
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
                .build();
        globalOrderCreateExecutor.execute(draft);
        return toResult(draft);
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private List<CheckoutGroupInfo> selectGroups(CheckoutPreviewInfo preview, Long shopId) {
        List<CheckoutGroupInfo> groups = preview.getGroups() == null ? List.of() : preview.getGroups();
        if (shopId == null) {
            return groups;
        }
        return groups.stream().filter(g -> shopId.equals(g.getShopId())).toList();
    }

    /**
     * 币种一致性：全部店铺分组必须同币种（跨币种禁止汇总，DDL 约束）。
     */
    private String resolveCurrency(List<CheckoutGroupInfo> groups) {
        String currency = null;
        for (CheckoutGroupInfo group : groups) {
            String current = group.getCurrency() == null ? null
                    : group.getCurrency().trim().toUpperCase(Locale.ROOT);
            if (currency == null) {
                currency = current;
            } else if (!currency.equals(current)) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_CURRENCY_MISMATCH,
                        Map.of("expected", currency, "actual", String.valueOf(current)));
            }
        }
        if (currency == null || currency.isBlank()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_CART_EMPTY);
        }
        return currency;
    }

    private TradeOrder buildOrder(Long tenantId, Long userId, CheckoutGroupInfo group, Long groupId,
                                  String currency, LocalDateTime paymentDeadline,
                                  Map<Long, ProductSkuSnapshotRpcInfo> snapshots) {
        Long orderId = IdWorker.getId();
        String orderNo = "TO" + IdWorker.getId();
        TradeOrder order = TradeOrder.create(orderId, tenantId, group.getShopId(), userId,
                groupId, orderNo, currency, paymentDeadline);
        for (CheckoutLineInfo line : group.getLines()) {
            ProductSkuSnapshotRpcInfo snapshot = snapshots.get(line.getSkuId());
            assertSkuSellable(snapshot, tenantId, group.getShopId(), line.getSkuId());
            // 下单价以 Product 最新快照为准（价格快照校验与刷新）
            long unitPrice = snapshot.getSalePrice();
            long quantity = line.getQuantity() == null ? 0 : line.getQuantity();
            TradeOrderItem item = TradeOrderItem.create(IdWorker.getId(), tenantId, group.getShopId(),
                    orderId, snapshot.getSpuId(), line.getSkuId(),
                    snapshot.getSpuName(), snapshot.getSkuName(), snapshot.getSpecJson(),
                    snapshot.getMainImage(), quantity, unitPrice, 0L);
            order.attachItem(item);
        }
        return order;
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

    private void assertSkuSellable(ProductSkuSnapshotRpcInfo snapshot, Long tenantId, Long shopId, Long skuId) {
        boolean sellable = snapshot != null
                && Integer.valueOf(1).equals(snapshot.getSkuStatus())
                && Integer.valueOf(1).equals(snapshot.getSpuStatus())
                && tenantId.equals(snapshot.getSpuTenantId())
                && shopId.equals(snapshot.getSpuShopId());
        if (!sellable) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SKU_SNAPSHOT_INVALID,
                    Map.of("skuId", String.valueOf(skuId)));
        }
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
