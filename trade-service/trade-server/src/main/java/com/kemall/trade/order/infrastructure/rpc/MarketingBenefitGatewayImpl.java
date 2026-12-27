package com.kemall.trade.order.infrastructure.rpc;

import com.kemall.marketing.api.rpc.CalculationRpcService;
import com.kemall.marketing.api.rpc.dto.CalculationRpcRequest;
import com.kemall.marketing.api.rpc.dto.CalculationRpcResponse;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.MarketingBenefitGateway;
import com.kemall.trade.order.domain.model.marketing.MarketingCalculation;
import com.kemall.trade.order.domain.model.marketing.MarketingCalculationCommand;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 营销试算网关 Dubbo 实现。
 *
 * <p>Provider 侧业务异常经 common-security 的 {@code KemallRpcExceptionFilter} 转换为
 * {@code RpcException("600xx:message")}：本适配器解析错误码后映射为交易侧 4507x，
 * 优惠券类错误（6004x/6005x/6006x）附带营销原始码与描述，便于前端定位。</p>
 */
@Slf4j
@Component
public class MarketingBenefitGatewayImpl implements MarketingBenefitGateway {

    /** 营销服务错误码段上界（60000 段） */
    private static final int MARKETING_CODE_LOWER = 60000;

    private static final int MARKETING_CODE_UPPER = 60100;

    private static final int CODE_CALCULATION_NOT_FOUND = 60060;

    private static final int CODE_CALCULATION_AMOUNT_INVALID = 60062;

    private static final int CODE_CALCULATION_INPUT_INVALID = 60064;

    @DubboReference(check = false, timeout = 8000, retries = 0)
    private CalculationRpcService calculationRpcService;

    @Override
    public MarketingCalculation calculate(MarketingCalculationCommand command) {
        CalculationRpcRequest request = new CalculationRpcRequest();
        request.setOrderGroupNo(command.orderGroupNo());
        request.setCouponCode(command.couponCode());
        List<CalculationRpcRequest.SubOrder> subOrders = new ArrayList<>(command.subOrders().size());
        for (MarketingCalculationCommand.SubOrder subOrder : command.subOrders()) {
            CalculationRpcRequest.SubOrder target = new CalculationRpcRequest.SubOrder();
            target.setOrderNo(subOrder.orderNo());
            target.setShopId(subOrder.shopId());
            List<CalculationRpcRequest.Item> items = new ArrayList<>(subOrder.items().size());
            for (MarketingCalculationCommand.Item item : subOrder.items()) {
                CalculationRpcRequest.Item itemTarget = new CalculationRpcRequest.Item();
                itemTarget.setLineNo(item.lineNo());
                itemTarget.setSkuId(item.skuId());
                itemTarget.setCategoryId(item.categoryId());
                itemTarget.setBrandId(item.brandId());
                itemTarget.setQuantity(item.quantity());
                itemTarget.setUnitPrice(item.unitPrice());
                itemTarget.setLineAmount(item.lineAmount());
                items.add(itemTarget);
            }
            target.setItems(items);
            subOrders.add(target);
        }
        request.setSubOrders(subOrders);
        try {
            return toDomain(calculationRpcService.calculate(request));
        } catch (RpcException e) {
            throw translate(e, "calculate");
        } catch (OrderBusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_RPC_FAILED,
                    Map.of("action", "calculate", "reason", String.valueOf(e.getMessage())));
        }
    }

    @Override
    public MarketingCalculation getByCalculationNo(String calculationNo) {
        if (calculationNo == null || calculationNo.isBlank()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_REQUIRED);
        }
        try {
            return toDomain(calculationRpcService.getByCalculationNo(calculationNo));
        } catch (RpcException e) {
            throw translate(e, "getByCalculationNo");
        } catch (OrderBusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_RPC_FAILED,
                    Map.of("action", "getByCalculationNo", "reason", String.valueOf(e.getMessage())));
        }
    }

    private MarketingCalculation toDomain(CalculationRpcResponse response) {
        if (response == null) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                    Map.of("rule", "营销试算结果为空"));
        }
        List<MarketingCalculation.SubOrder> subOrders = new ArrayList<>();
        if (response.getSubOrders() != null) {
            for (CalculationRpcResponse.SubOrder subOrder : response.getSubOrders()) {
                List<MarketingCalculation.Line> lines = new ArrayList<>();
                if (subOrder.getLines() != null) {
                    for (CalculationRpcResponse.Line line : subOrder.getLines()) {
                        lines.add(new MarketingCalculation.Line(line.getLineNo(), line.getSkuId(),
                                line.getOriginalAmount(), line.getActivityDiscount(), line.getCouponDiscount()));
                    }
                }
                List<MarketingCalculation.Usage> usages = new ArrayList<>();
                if (subOrder.getUsages() != null) {
                    for (CalculationRpcResponse.Usage usage : subOrder.getUsages()) {
                        usages.add(new MarketingCalculation.Usage(usage.getPromotionType() == null ? 0 : usage.getPromotionType(),
                                usage.getPromotionId(), usage.getRuleVersion(), usage.getDiscountAmount()));
                    }
                }
                subOrders.add(new MarketingCalculation.SubOrder(subOrder.getOrderNo(), subOrder.getShopId(),
                        subOrder.getOriginalAmount(), subOrder.getActivityDiscount(), subOrder.getCouponDiscount(),
                        lines, usages));
            }
        }
        return new MarketingCalculation(response.getCalculationNo(), response.getOrderGroupNo(),
                response.getStatus() == null ? MarketingCalculation.STATUS_PREVIEW : response.getStatus(),
                response.getOriginalAmount(), response.getPromotionDiscount(), response.getCouponDiscount(),
                response.getTotalDiscount(), response.getPayableAmount(), response.getExpiredAt(), subOrders);
    }

    /**
     * RPC 异常翻译：解析 {@code code:message} 前缀，区分试算结果类与优惠券类错误。
     */
    private OrderBusinessException translate(RpcException e, String action) {
        String raw = e.getMessage() == null ? "" : e.getMessage();
        int separator = raw.indexOf(':');
        if (separator > 0) {
            String codePart = raw.substring(0, separator).trim();
            if (codePart.length() == 5 && codePart.chars().allMatch(Character::isDigit)) {
                int code = Integer.parseInt(codePart);
                String detail = raw.substring(separator + 1);
                if (code == CODE_CALCULATION_NOT_FOUND) {
                    return new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_REQUIRED,
                            Map.of("marketingCode", codePart, "marketingMessage", detail));
                }
                if (code == CODE_CALCULATION_AMOUNT_INVALID || code == CODE_CALCULATION_INPUT_INVALID) {
                    return new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_AMOUNT_INVALID,
                            Map.of("marketingCode", codePart, "marketingMessage", detail));
                }
                if (code >= MARKETING_CODE_LOWER && code < MARKETING_CODE_UPPER) {
                    return new OrderBusinessException(OrderErrorCode.ORDER_COUPON_UNAVAILABLE,
                            Map.of("marketingCode", codePart, "marketingMessage", detail));
                }
            }
        }
        log.warn("[TRADE][MARKETING] 营销 RPC 调用失败 action={} reason={}", action, raw);
        return new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_RPC_FAILED,
                Map.of("action", action, "reason", raw));
    }
}
