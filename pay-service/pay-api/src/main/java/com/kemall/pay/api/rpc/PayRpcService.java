package com.kemall.pay.api.rpc;

import com.kemall.pay.api.rpc.dto.CreatePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.PaymentRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;

/**
 * 支付服务 RPC 契约（Dubbo）。
 *
 * <p><b>本期仅提供契约，pay-server 后续阶段实现</b>；交易服务（trace-service）
 * 按下单创建支付单（本地消息表投递）、取消关单、退款四条链路编排。</p>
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
     * 发起退款（幂等）：同 key 重复调用不产生新退款单。
     *
     * @param idempotencyKey 幂等键（建议 = 订单号 + 退款批次号）
     */
    RefundRpcInfo refund(String idempotencyKey, RefundRpcRequest request);
}
