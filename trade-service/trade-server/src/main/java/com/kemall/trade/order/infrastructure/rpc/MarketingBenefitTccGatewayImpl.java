package com.kemall.trade.order.infrastructure.rpc;

import com.kemall.marketing.api.rpc.MarketingBenefitTccAction;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.MarketingBenefitTccGateway;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 营销权益锁定 TCC 网关 Dubbo 实现。
 *
 * <p>必须在 Seata 全局事务内调用：xid 由 Seata Dubbo 过滤器自动透传，
 * 营销侧注册为 TCC 分支（fence 模式，空回滚/悬挂/重试幂等由框架保证）。</p>
 */
@Slf4j
@Component
public class MarketingBenefitTccGatewayImpl implements MarketingBenefitTccGateway {

    /** 优惠券/权益类营销错误码前缀（6004x/6005x/6006x/6007x） */
    private static final int MARKETING_CODE_LOWER = 60000;

    private static final int MARKETING_CODE_UPPER = 60100;

    @DubboReference(check = false, timeout = 8000, retries = 0)
    private MarketingBenefitTccAction marketingBenefitTccAction;

    @Override
    public boolean tryLock(long tenantId, String calculationNo, String orderGroupNo) {
        try {
            return marketingBenefitTccAction.tryLock(null, tenantId, calculationNo, orderGroupNo);
        } catch (RpcException e) {
            throw translate(e, calculationNo);
        } catch (Exception e) {
            log.warn("[TRADE][MARKETING-TCC] 权益锁定调用失败 calculationNo={} reason={}",
                    calculationNo, e.getMessage());
            throw new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_RPC_FAILED,
                    Map.of("service", "marketing-service", "calculationNo", String.valueOf(calculationNo),
                            "reason", String.valueOf(e.getMessage())));
        }
    }

    /**
     * RPC 异常翻译：营销业务码透传为优惠券不可用，其余归为营销服务调用失败。
     */
    private OrderBusinessException translate(RpcException e, String calculationNo) {
        String raw = e.getMessage() == null ? "" : e.getMessage();
        int separator = raw.indexOf(':');
        if (separator > 0) {
            String codePart = raw.substring(0, separator).trim();
            if (codePart.length() == 5 && codePart.chars().allMatch(Character::isDigit)) {
                int code = Integer.parseInt(codePart);
                if (code >= MARKETING_CODE_LOWER && code < MARKETING_CODE_UPPER) {
                    return new OrderBusinessException(OrderErrorCode.ORDER_COUPON_UNAVAILABLE,
                            Map.of("marketingCode", codePart, "marketingMessage", raw.substring(separator + 1)));
                }
            }
        }
        log.warn("[TRADE][MARKETING-TCC] 权益锁定 RPC 失败 calculationNo={} reason={}", calculationNo, raw);
        return new OrderBusinessException(OrderErrorCode.ORDER_MARKETING_RPC_FAILED,
                Map.of("service", "marketing-service", "calculationNo", String.valueOf(calculationNo),
                        "reason", raw));
    }
}
