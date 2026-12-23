package com.kemall.pay.api.rpc;

import com.kemall.pay.api.rpc.dto.CreatePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.ExecutePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.PayCloseRpcResult;
import com.kemall.pay.api.rpc.dto.PaymentAttemptRpcInfo;
import com.kemall.pay.api.rpc.dto.PaymentRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;

/**
 * 支付服务 RPC 契约（Dubbo）。
 *
 * <p>交易服务（trace-service）按下单创建支付单（本地消息表投递 Kafka）、取消关单、退款
 * 四条链路编排；本期 pay-server 已实现创建支付单与关单，退款为契约占位。</p>
 *
 * <p>通用约定：</p>
 * <ul>
 *   <li>写操作（createPayment / closePayment / refund）均为幂等操作，调用方须传入
 *       全局唯一的 {@code idempotencyKey}（显式首参，不依赖请求头）；</li>
 *   <li>RPC 结果未知时必须以同一幂等身份查询/重放，禁止新建支付单、关闭或退款；</li>
 *   <li>{@code close} 与 {@code pay} 的串行化由 Pay 侧保证（同一支付单同一时刻只发生其一）。</li>
 * </ul>
 */
public interface PayRpcService {

    /**
     * 创建支付单（幂等）：同 key 重复调用返回首次创建结果。
     *
     * @param idempotencyKey 幂等键（建议 = 订单号 + 支付尝试序号）
     */
    PaymentRpcInfo createPayment(String idempotencyKey, CreatePaymentRpcRequest request);

    /**
     * 按支付单号查询支付单当前状态（用于 RPC 结果未知时的同身份重放）。
     */
    PaymentRpcInfo queryPayment(String paymentNo);

    /**
     * 关闭支付单（幂等）：用于未支付取消/超时关闭。
     *
     * @param idempotencyKey 幂等键
     * @param paymentNo      Pay 服务支付单号
     * @param reasonType     关闭原因类型（1超时关闭 2用户取消 3商家取消 4平台取消）
     */
    PaymentRpcInfo closePayment(String idempotencyKey, String paymentNo, Integer reasonType);

    /**
     * 按订单号关闭支付单（幂等）：用于「支付单可能尚未创建」的取消/超时场景。
     *
     * <p>与 {@link #createPayment} 的竞态由 Pay 侧两段式幂等登记保证，不依赖时间先后：
     * 关闭意图先登记时，创建路径会把支付单直接创建为「4已关闭」并投递
     * {@code PAYMENT_CREATED}（status=4）。因此调用方拿到 {@code REGISTERED}
     * 也可直接推进本地关闭流程，后续事件只做占位记录终结。</p>
     *
     * <p>本方法不需要幂等键：业务身份（订单号）本身就是幂等键，
     * 与创建路径共用同一订单号登记关闭意图。</p>
     *
     * @param tenantId   租户 ID
     * @param orderId    Trade 订单 ID（与 tenantId 组成唯一键 uk_tenant_order）
     * @param orderNo    Trade 订单号
     * @param reasonType 关闭原因类型（1超时关闭 2用户取消 3商家取消 4平台取消）
     */
    PayCloseRpcResult closePaymentByOrder(Long tenantId, Long orderId, String orderNo, Integer reasonType);

    /**
     * 发起退款（幂等）：同 key 重复调用不产生新退款单。
     *
     * @param idempotencyKey 幂等键（建议 = 订单号 + 退款批次号）
     */
    RefundRpcInfo refund(String idempotencyKey, RefundRpcRequest request);

    /**
     * 发起支付执行（幂等）：驱动指定 attempt 向支付通道发起执行。
     *
     * <p>同幂等键重复调用会返回首次执行结果，不会再次向通道发起请求。</p>
     *
     * @param idempotencyKey 幂等键（建议 = paymentNo + "-" + attemptNo）
     */
    PaymentAttemptRpcInfo executePayment(String idempotencyKey, ExecutePaymentRpcRequest request);

    /**
     * 重新支付（幂等）：无待执行/处理中 attempt 时新建 max+1 并执行。
     *
     * <p>调用方传入幂等键（建议 = 订单号 + 重新支付序号），Pay 侧保证同支付单
     * 同一时刻只存在一个未完成 attempt（行锁串行化）。</p>
     *
     * <p>余额通道（providerType=ACCOUNT）：若最新 attempt 结果未知，先按其 request_no
     * 查询账户侧冻结/核销状态收敛——已核销直接确认成功返回；仅冻结则先解冻再新建。</p>
     *
     * @param idempotencyKey 幂等键
     * @param paymentNo      Pay 支付单号
     * @param providerType   支付通道类型（余额支付填 ACCOUNT，桩实现填 STUB）
     * @param paymentMethod  支付方式（余额支付填 BALANCE；落 payment.payment_method，可空）
     */
    PaymentAttemptRpcInfo repayPayment(String idempotencyKey, String paymentNo, String providerType,
                                       String paymentMethod);
}
