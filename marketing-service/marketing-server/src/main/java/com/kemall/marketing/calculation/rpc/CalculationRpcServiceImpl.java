package com.kemall.marketing.calculation.rpc;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.security.context.UserContext;
import com.kemall.marketing.api.rpc.CalculationRpcService;
import com.kemall.marketing.api.rpc.dto.CalculationRpcRequest;
import com.kemall.marketing.api.rpc.dto.CalculationRpcResponse;
import com.kemall.marketing.calculation.application.command.CalculationCommand;
import com.kemall.marketing.calculation.application.dto.CalculationResp;
import com.kemall.marketing.calculation.application.service.CalculationAppService;
import com.kemall.marketing.calculation.application.service.CalculationQueryAppService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.ArrayList;
import java.util.List;

/**
 * 营销计算 RPC 实现。
 *
 * <p>租户与用户身份从 Dubbo 透传 JWT 重建的安全上下文获取，不信任入参。</p>
 */
@DubboService
@RequiredArgsConstructor
public class CalculationRpcServiceImpl implements CalculationRpcService {

    private final CalculationAppService calculationAppService;
    private final CalculationQueryAppService calculationQueryAppService;

    @Override
    public CalculationRpcResponse calculate(CalculationRpcRequest request) {
        ConsumerSpaceContext space = UserContext.requiredConsumerSpace();
        long userId = UserContext.required().getUserId();
        CalculationCommand command = toCommand(request);
        CalculationResp resp = calculationAppService.calculate(command, space.getTenantId(), userId);
        return toRpcResponse(resp);
    }

    @Override
    public CalculationRpcResponse getByCalculationNo(String calculationNo) {
        ConsumerSpaceContext space = UserContext.requiredConsumerSpace();
        long userId = UserContext.required().getUserId();
        CalculationResp resp = calculationQueryAppService.detail(space.getTenantId(), userId, calculationNo);
        return toRpcResponse(resp);
    }

    private CalculationCommand toCommand(CalculationRpcRequest request) {
        CalculationCommand command = new CalculationCommand();
        command.setOrderGroupNo(request.getOrderGroupNo());
        command.setCouponCode(request.getCouponCode());
        List<CalculationCommand.SubOrderCommand> subOrders = new ArrayList<>();
        if (request.getSubOrders() != null) {
            for (CalculationRpcRequest.SubOrder subOrder : request.getSubOrders()) {
                CalculationCommand.SubOrderCommand target = new CalculationCommand.SubOrderCommand();
                target.setOrderNo(subOrder.getOrderNo());
                target.setShopId(subOrder.getShopId());
                List<CalculationCommand.ItemCommand> items = new ArrayList<>();
                if (subOrder.getItems() != null) {
                    for (CalculationRpcRequest.Item item : subOrder.getItems()) {
                        CalculationCommand.ItemCommand itemCommand = new CalculationCommand.ItemCommand();
                        itemCommand.setLineNo(item.getLineNo());
                        itemCommand.setSkuId(item.getSkuId());
                        itemCommand.setCategoryId(item.getCategoryId());
                        itemCommand.setBrandId(item.getBrandId());
                        itemCommand.setQuantity(item.getQuantity());
                        itemCommand.setUnitPrice(item.getUnitPrice());
                        itemCommand.setLineAmount(item.getLineAmount());
                        items.add(itemCommand);
                    }
                }
                target.setItems(items);
                subOrders.add(target);
            }
        }
        command.setSubOrders(subOrders);
        return command;
    }

    private CalculationRpcResponse toRpcResponse(CalculationResp resp) {
        CalculationRpcResponse response = new CalculationRpcResponse();
        response.setCalculationNo(resp.getCalculationNo());
        response.setOrderGroupNo(resp.getOrderGroupNo());
        response.setStatus(resp.getStatus());
        response.setOriginalAmount(resp.getOriginalAmount());
        response.setPromotionDiscount(resp.getPromotionDiscount());
        response.setCouponDiscount(resp.getCouponDiscount());
        response.setTotalDiscount(resp.getTotalDiscount());
        response.setPayableAmount(resp.getPayableAmount());
        response.setExpiredAt(resp.getExpiredAt());

        List<CalculationRpcResponse.SubOrder> subOrders = new ArrayList<>();
        if (resp.getSubOrders() != null) {
            for (CalculationResp.SubOrderResp subOrder : resp.getSubOrders()) {
                CalculationRpcResponse.SubOrder target = new CalculationRpcResponse.SubOrder();
                target.setOrderNo(subOrder.getOrderNo());
                target.setShopId(subOrder.getShopId());
                target.setOriginalAmount(subOrder.getOriginalAmount());
                target.setActivityDiscount(subOrder.getActivityDiscount());
                target.setCouponDiscount(subOrder.getCouponDiscount());

                List<CalculationRpcResponse.Line> lines = new ArrayList<>();
                if (subOrder.getLines() != null) {
                    for (CalculationResp.LineResp line : subOrder.getLines()) {
                        CalculationRpcResponse.Line lineTarget = new CalculationRpcResponse.Line();
                        lineTarget.setLineNo(line.getLineNo());
                        lineTarget.setSkuId(line.getSkuId());
                        lineTarget.setOriginalAmount(line.getOriginalAmount());
                        lineTarget.setActivityDiscount(line.getActivityDiscount());
                        lineTarget.setCouponDiscount(line.getCouponDiscount());
                        lines.add(lineTarget);
                    }
                }
                target.setLines(lines);

                List<CalculationRpcResponse.Usage> usages = new ArrayList<>();
                if (subOrder.getUsages() != null) {
                    for (CalculationResp.UsageResp usage : subOrder.getUsages()) {
                        CalculationRpcResponse.Usage usageTarget = new CalculationRpcResponse.Usage();
                        usageTarget.setPromotionType(usage.getPromotionType());
                        usageTarget.setPromotionId(usage.getPromotionId());
                        usageTarget.setRuleVersion(usage.getRuleVersion());
                        usageTarget.setUsageGroupNo(usage.getUsageGroupNo());
                        usageTarget.setDiscountAmount(usage.getDiscountAmount());
                        usages.add(usageTarget);
                    }
                }
                target.setUsages(usages);
                subOrders.add(target);
            }
        }
        response.setSubOrders(subOrders);
        return response;
    }
}
