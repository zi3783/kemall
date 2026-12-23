package com.kemall.trade.order.domain.gateway;

import com.kemall.pay.api.rpc.dto.ExecutePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.PayCloseRpcResult;
import com.kemall.pay.api.rpc.dto.PaymentAttemptRpcInfo;
import com.kemall.pay.api.rpc.dto.PaymentRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;

/**
 * 支付服务网关（domain 端口，infra 层 Dubbo 实现）。
 *
 * <p>下单创建支付单不走本网关（由 Outbox 投递 {@code ORDER_PAYMENT_CREATE}），
 * 本网关只承载取消/退款流程中的同步调用：关闭支付单、查询支付单（结果未知时同身份重放）、
 * 发起退款。</p>
 */
public interface PayGateway {

    /**
     * 关闭支付单（幂等）：用于未支付取消/超时关闭。
     *
     * @param reasonType 1超时关闭 2用户取消 3商家取消 4平台取消
     */
    PaymentRpcInfo closePayment(String idempotencyKey, String paymentNo, Integer reasonType);

    /**
     * 按订单号关闭支付单（幂等）：用于「支付记录仍处于 8 支付单创建中、尚无支付单号」的场景。
     *
     * <p>Pay 侧用同一订单号登记关闭意图：返回 CLOSED 表示支付单已关闭；
     * 返回 REGISTERED 表示支付单尚未创建但关闭意图已登记，创建路径会把支付单
     * 直接创建为已关闭（并投递 status=4 的 PAYMENT_CREATED）。两种情况本地都可直接推进关闭。</p>
     */
    PayCloseRpcResult closePaymentByOrder(long tenantId, long orderId, String orderNo, Integer reasonType);

    /**
     * 按支付单号查询（RPC 结果未知时确认实际状态）。
     */
    PaymentRpcInfo queryPayment(String paymentNo);

    /**
     * 发起退款（幂等）。
     */
    RefundRpcInfo refund(String idempotencyKey, RefundRpcRequest request);

    /**
     * 发起支付执行（幂等）：C 端用户点击「立即支付」时驱动已有 attempt。
     */
    PaymentAttemptRpcInfo executePayment(String idempotencyKey, ExecutePaymentRpcRequest request);

    /**
     * 重新支付（幂等）：上一笔 attempt 明确失败后新建 attempt(max+1) 并执行。
     *
     * <p>余额通道（ACCOUNT）：若最新 attempt 结果未知，Pay 侧先按其 request_no 查询
     * 账户侧资金状态收敛——已核销直接确认成功返回；仅冻结则先解冻再新建。</p>
     *
     * @param paymentMethod 支付方式（BALANCE 透传，可空）
     */
    PaymentAttemptRpcInfo repayPayment(String idempotencyKey, String paymentNo, String providerType,
                                       String paymentMethod);
}
