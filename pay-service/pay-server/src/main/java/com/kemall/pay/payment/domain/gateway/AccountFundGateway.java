package com.kemall.pay.payment.domain.gateway;

import com.kemall.account.api.rpc.dto.FundOperationRpcResult;
import com.kemall.account.api.rpc.dto.FundRpcResult;

/**
 * 账户资金网关端口（DDD Gateway）：余额支付通道（providerType=ACCOUNT）。
 *
 * <p>编排语义（本端口内完成，Pay 侧两段事务外调用）：</p>
 * <pre>
 * execute：冻结 ──成功──▶ 核销（扣减冻结）= SUCCESS（携带 accountId 供退款回执链路）
 *              │              └─核销失败但已冻结 = UNKNOWN（保持冻结，查询收敛）
 *              └─冻结明确失败（余额不足等）= FAILED（资金未动，无需解冻）
 *                冻结成功但核销前异常 = UNKNOWN（不解冻，防结果未知下错误回滚）
 * </pre>
 *
 * <p>结果语义与 {@link PayProviderGateway} 三态一致：</p>
 * <ul>
 *   <li>SUCCESS / FAILED = 明确结果，FAILED 时资金已回到可用余额；</li>
 *   <li>UNKNOWN = 冻结资金在途结果未知，禁止解冻（避免「解冻后通道实际已核销」的双花），
 *       调用方须按同 requestNo 经 {@link #queryOperation} 收敛；</li>
 *   <li>Dubbo 异常一律在实现内转换为 UNKNOWN 语义，不向调用方抛出。</li>
 * </ul>
 */
public interface AccountFundGateway {

    /** 余额支付通道类型标识（payment_attempt.provider_type） */
    String PROVIDER_TYPE_ACCOUNT = "ACCOUNT";

    /**
     * 余额支付执行：冻结 →（成功）核销 /（明确失败）解冻回滚。
     */
    ProviderExecuteResult execute(ProviderExecuteRequest request);

    /**
     * 余额退款：账户侧入账由 Pay 确认退款成功后的 REFUND_RESULT 事件驱动，
     * 通道层无外部资金动作，直接返回成功（providerTransactionNo = 退款单号）。
     */
    ProviderRefundResult refund(ProviderRefundRequest request);

    /**
     * 解冻（repay 收敛 / 回滚：释放指定幂等键对应的在途冻结）。
     *
     * @param requestNo   解冻幂等键（原冻结 requestNo + "-RELEASE"）
     * @param tenantId    租户 ID
     * @param accountId   账户 ID（冻结成功回执）
     * @param businessType 业务类型（须与冻结命令一致）
     * @param businessNo  业务单号（须与冻结命令一致）
     * @return 解冻结果；RPC 异常时返回 success=false 且 errorCode=RPC_EXCEPTION（视为未确认）
     */
    FundRpcResult releaseFreeze(String requestNo, Long tenantId, Long accountId,
                                String businessType, String businessNo);

    /**
     * 按幂等键查询资金操作状态（repay 收敛：CAPTURE_FROZEN / FREEZE / RELEASE_FROZEN）。
     *
     * @return status = SUCCESS / PROCESSING / FAILED；null（含 RPC 异常）表示未确认
     */
    FundOperationRpcResult queryOperation(String operationType, String requestNo,
                                          Long tenantId, Long accountId);
}
