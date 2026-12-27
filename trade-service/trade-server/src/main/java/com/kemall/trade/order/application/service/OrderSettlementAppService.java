package com.kemall.trade.order.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.cart.api.dto.cartcheckout.CheckoutGroupInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutLineInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewInfo;
import com.kemall.common.security.context.UserContext;
import com.kemall.product.api.rpc.ProductSkuSnapshotRpcInfo;
import com.kemall.trade.order.application.dto.SettlementCommand;
import com.kemall.trade.order.application.dto.SettlementResult;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.CartCheckoutGateway;
import com.kemall.trade.order.domain.gateway.MarketingBenefitGateway;
import com.kemall.trade.order.domain.model.marketing.MarketingCalculation;
import com.kemall.trade.order.domain.model.marketing.MarketingCalculationCommand;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 结算试算应用服务（结算页数据源）。
 *
 * <p>职责：购物车分组 → SKU 快照 → 预生成订单组号/子订单号 → 营销试算（落 PREVIEW 快照）
 * → 返回逐店铺优惠与应付金额。本接口不落交易库、不做请求级幂等；
 * 一次结算对应一个 {@code calculationNo}，只能被一次下单消费。</p>
 *
 * <p>订单号在此预生成：营销 Confirm 阶段按快照中的订单号写 promotion_usage，
 * 后续支付/取消事件又按真实订单号回查，因此结算单号必须被下单原样复用。</p>
 */
@Service
@RequiredArgsConstructor
public class OrderSettlementAppService {

    /** 营销试算子订单上限 */
    private static final int MAX_SUB_ORDERS = 20;

    /** 营销试算单子订单明细行上限 */
    private static final int MAX_ITEMS_PER_SUB_ORDER = 200;

    private final CartCheckoutGateway cartCheckoutGateway;

    private final CheckoutGroupSupport checkoutGroupSupport;

    private final MarketingBenefitGateway marketingBenefitGateway;

    /**
     * 执行结算试算。
     */
    public SettlementResult settle(SettlementCommand command) {
        Long userId = command.getUserId() != null ? command.getUserId() : UserContext.required().getUserId();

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
        if (groups.size() > MAX_SUB_ORDERS) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                    Map.of("rule", "子订单数量超限", "max", MAX_SUB_ORDERS, "actual", groups.size()));
        }
        String currency = checkoutGroupSupport.resolveCurrency(groups);
        long tenantId = groups.get(0).getTenantId();

        List<Long> skuIds = new ArrayList<>();
        for (CheckoutGroupInfo group : groups) {
            List<CheckoutLineInfo> lines = group.getLines() == null ? List.of() : group.getLines();
            if (lines.size() > MAX_ITEMS_PER_SUB_ORDER) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                        Map.of("rule", "单店铺明细行超限", "shopId", group.getShopId(),
                                "max", MAX_ITEMS_PER_SUB_ORDER, "actual", lines.size()));
            }
            lines.forEach(line -> skuIds.add(line.getSkuId()));
        }
        Map<Long, ProductSkuSnapshotRpcInfo> snapshots = checkoutGroupSupport.loadSnapshots(skuIds);

        boolean asGroup = command.isForceGroup() || groups.size() > 1;
        String groupNo = asGroup ? "TG" + IdWorker.getId() : null;

        // 预生成单号并按店铺装配试算入参
        Map<String, PlannedGroup> plannedByOrderNo = new LinkedHashMap<>();
        List<MarketingCalculationCommand.SubOrder> subOrders = new ArrayList<>(groups.size());
        for (CheckoutGroupInfo group : groups) {
            PlannedGroup planned = planGroup(tenantId, group, snapshots);
            plannedByOrderNo.put(planned.orderNo, planned);
            subOrders.add(planned.toCommand());
        }
        String marketingOrderGroupNo = asGroup ? groupNo : plannedByOrderNo.keySet().iterator().next();

        String couponCode = command.getCouponCode() == null || command.getCouponCode().isBlank()
                ? null : command.getCouponCode().trim();
        MarketingCalculation calculation = marketingBenefitGateway.calculate(new MarketingCalculationCommand(
                marketingOrderGroupNo, couponCode, subOrders));

        assertCalculationMatches(calculation, marketingOrderGroupNo, plannedByOrderNo);
        return toResult(calculation, groupNo, currency, plannedByOrderNo);
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    /**
     * 单店铺计划：订单号 + 明细行（单价取 Product 最新售价，与下单落库口径一致）。
     */
    private PlannedGroup planGroup(long tenantId, CheckoutGroupInfo group,
                                   Map<Long, ProductSkuSnapshotRpcInfo> snapshots) {
        List<CheckoutLineInfo> lines = group.getLines() == null ? List.of() : group.getLines();
        List<PlannedItem> items = new ArrayList<>(lines.size());
        long total = 0L;
        for (CheckoutLineInfo line : lines) {
            ProductSkuSnapshotRpcInfo snapshot = snapshots.get(line.getSkuId());
            checkoutGroupSupport.assertSkuSellable(snapshot, tenantId, group.getShopId(), line.getSkuId(),
                    ProductSkuSnapshotRpcInfo.SALE_MODE_NORMAL);
            long unitPrice = snapshot.getSalePrice() == null ? 0L : snapshot.getSalePrice();
            int quantity = line.getQuantity() == null ? 0 : line.getQuantity();
            long lineAmount = unitPrice * quantity;
            total += lineAmount;
            items.add(new PlannedItem(line.getSkuId(), quantity, unitPrice, lineAmount,
                    snapshot.getCategoryId() == null ? 0L : snapshot.getCategoryId(),
                    snapshot.getBrandId() == null ? 0L : snapshot.getBrandId()));
        }
        return new PlannedGroup(group.getShopId(), "TO" + IdWorker.getId(), total, items);
    }

    /**
     * 试算结果与入参一致性：组号、子订单号集合必须完全对应，否则视为营销侧异常。
     */
    private void assertCalculationMatches(MarketingCalculation calculation, String marketingOrderGroupNo,
                                          Map<String, PlannedGroup> plannedByOrderNo) {
        if (calculation == null || !Objects.equals(marketingOrderGroupNo, calculation.orderGroupNo())) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                    Map.of("rule", "试算订单组号不一致",
                            "expected", marketingOrderGroupNo,
                            "actual", calculation == null ? "null" : String.valueOf(calculation.orderGroupNo())));
        }
        if (calculation.subOrders() == null || calculation.subOrders().size() != plannedByOrderNo.size()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                    Map.of("rule", "试算子订单数量不一致"));
        }
        for (MarketingCalculation.SubOrder subOrder : calculation.subOrders()) {
            if (!plannedByOrderNo.containsKey(subOrder.orderNo())) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                        Map.of("rule", "试算子订单号不在本次结算范围内", "orderNo", String.valueOf(subOrder.orderNo())));
            }
        }
    }

    private SettlementResult toResult(MarketingCalculation calculation, String groupNo, String currency,
                                      Map<String, PlannedGroup> plannedByOrderNo) {
        List<SettlementResult.Group> groups = new ArrayList<>(calculation.subOrders().size());
        for (MarketingCalculation.SubOrder subOrder : calculation.subOrders()) {
            PlannedGroup planned = plannedByOrderNo.get(subOrder.orderNo());
            Map<Long, PlannedItem> itemBySku = new HashMap<>(planned.items.size() * 2);
            planned.items.forEach(item -> itemBySku.put(item.skuId, item));

            List<SettlementResult.Line> lines = new ArrayList<>(subOrder.lines().size());
            for (MarketingCalculation.Line line : subOrder.lines()) {
                PlannedItem item = itemBySku.get(line.skuId());
                if (item == null) {
                    throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                            Map.of("rule", "试算明细行不在结算范围内", "skuId", line.skuId(),
                                    "orderNo", subOrder.orderNo()));
                }
                assertLineAmountConsistent(line, subOrder, item);
                lines.add(SettlementResult.Line.builder()
                        .skuId(line.skuId())
                        .quantity(item.quantity)
                        .unitPrice(item.unitPrice)
                        .originalAmount(line.originalAmount())
                        .activityDiscount(line.activityDiscount())
                        .couponDiscount(line.couponDiscount())
                        .payableAmount(line.originalAmount() - line.totalDiscount())
                        .build());
            }
            groups.add(SettlementResult.Group.builder()
                    .shopId(subOrder.shopId())
                    .orderNo(subOrder.orderNo())
                    .originalAmount(subOrder.originalAmount())
                    .activityDiscount(subOrder.activityDiscount())
                    .couponDiscount(subOrder.couponDiscount())
                    .payableAmount(subOrder.payableAmount())
                    .lines(lines)
                    .build());
        }
        return SettlementResult.builder()
                .calculationNo(calculation.calculationNo())
                .orderGroupNo(groupNo)
                .currency(currency)
                .originalAmount(calculation.originalAmount())
                .activityDiscount(calculation.promotionDiscount())
                .couponDiscount(calculation.couponDiscount())
                .totalDiscount(calculation.totalDiscount())
                .payableAmount(calculation.payableAmount())
                .expiresAt(calculation.expiredAt())
                .groups(groups)
                .build();
    }

    /**
     * 明细金额口径校验：营销回传的原价必须等于交易侧「单价 × 数量」。
     */
    private void assertLineAmountConsistent(MarketingCalculation.Line line,
                                            MarketingCalculation.SubOrder subOrder, PlannedItem item) {
        if (line.originalAmount() != item.lineAmount) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                    Map.of("rule", "明细行原价与试算不一致", "orderNo", subOrder.orderNo(),
                            "skuId", line.skuId(), "expected", item.lineAmount,
                            "actual", line.originalAmount()));
        }
    }

    private record PlannedItem(long skuId, int quantity, long unitPrice, long lineAmount,
                               long categoryId, long brandId) {
    }

    private record PlannedGroup(long shopId, String orderNo, long originalAmount, List<PlannedItem> items) {

        MarketingCalculationCommand.SubOrder toCommand() {
            List<MarketingCalculationCommand.Item> commandItems = new ArrayList<>(items.size());
            for (PlannedItem item : items) {
                commandItems.add(new MarketingCalculationCommand.Item(item.skuId, item.skuId,
                        item.categoryId, item.brandId, item.quantity, item.unitPrice, item.lineAmount));
            }
            return new MarketingCalculationCommand.SubOrder(orderNo, shopId, commandItems);
        }
    }
}
