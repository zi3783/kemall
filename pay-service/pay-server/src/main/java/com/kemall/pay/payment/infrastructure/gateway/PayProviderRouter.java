package com.kemall.pay.payment.infrastructure.gateway;

import com.kemall.pay.payment.domain.gateway.PayProviderGateway;
import com.kemall.pay.payment.domain.gateway.ProviderExecuteRequest;
import com.kemall.pay.payment.domain.gateway.ProviderExecuteResult;
import com.kemall.pay.payment.domain.gateway.ProviderRefundRequest;
import com.kemall.pay.payment.domain.gateway.ProviderRefundResult;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 支付通道路由器（{@code @Primary}）：按 attempt 的 providerType 分发到具体通道。
 *
 * <p>ACCOUNT = 账户余额通道（{@link AccountFundGatewayDubboAdapter}）；
 * 其余（STUB / 未来微信、支付宝）走桩实现。通道决策在 attempt.beginExecute 时已固化，
 * 路由只做分发，不做通道选择。</p>
 */
@Component
@Primary
@RequiredArgsConstructor
public class PayProviderRouter implements PayProviderGateway {

    private final AccountFundGatewayDubboAdapter accountFundGateway;

    private final StubPayProviderGateway stubPayProviderGateway;

    @Override
    public ProviderExecuteResult execute(ProviderExecuteRequest request) {
        if (AccountFundGatewayDubboAdapter.PROVIDER_TYPE_ACCOUNT.equals(request.getProviderType())) {
            return accountFundGateway.execute(request);
        }
        return stubPayProviderGateway.execute(request);
    }

    @Override
    public ProviderRefundResult refund(ProviderRefundRequest request) {
        if (AccountFundGatewayDubboAdapter.PROVIDER_TYPE_ACCOUNT.equals(request.getProviderType())) {
            return accountFundGateway.refund(request);
        }
        return stubPayProviderGateway.refund(request);
    }
}
