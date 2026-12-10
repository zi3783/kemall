package com.kemall.trace.api.rpc;

import com.kemall.trace.api.rpc.dto.CreatePaymentRpcRequest;
import com.kemall.trace.api.rpc.dto.PaymentRpcInfo;
import com.kemall.trace.api.rpc.dto.RefundRpcInfo;
import com.kemall.trace.api.rpc.dto.RefundRpcRequest;

/**
 * Pay 服务 RPC 契约（占位）。
 *
 * <p><b>本期 Pay 服务不建设</b>，本接口仅为 trace-service 侧的契约占位：
 * 订单创建（创建支付单）、超时关闭（关闭支付单）、取消（退款）流程按此契约
 * 编排，具体实现由后续阶段以本地桩或真实 Pay 服务接入提供。</p>
 *
 * <p>Pay 服务建成后将提供 pay-api 模块承载正式契约，届时本接口与 DTO
 * 整体删除，调用方切换为 pay-api 依赖。</p>
 *
 * <p>约定与库存 RPC 一致：写操作（createPayment / closePayment / refund）
 * 为幂等操作，调用方须传入全局唯一的 {@code idempotencyKey}；RPC 结果未知时
 * 必须以同一幂等身份查询/重放，禁止新建支付单、关闭或退款。</p>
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
     * 关闭支付单（幂等）：用于超时关闭/取消流程；
     * close 与 pay 的串行化由 Pay 侧保证（同一支付单同一时刻只发生其一）。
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
