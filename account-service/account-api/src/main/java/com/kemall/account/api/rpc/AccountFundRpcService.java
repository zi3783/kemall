package com.kemall.account.api.rpc;

import com.kemall.account.api.rpc.dto.FundCaptureRpcRequest;
import com.kemall.account.api.rpc.dto.FundFreezeRpcRequest;
import com.kemall.account.api.rpc.dto.FundOperationQueryRpcRequest;
import com.kemall.account.api.rpc.dto.FundOperationRpcResult;
import com.kemall.account.api.rpc.dto.FundRefundRpcRequest;
import com.kemall.account.api.rpc.dto.FundReleaseRpcRequest;
import com.kemall.account.api.rpc.dto.FundRpcResult;

/**
 * 账户资金命令 RPC 契约（Dubbo），供支付服务执行「余额支付 / 余额退款」。
 *
 * <p>余额支付编排（Pay 侧驱动，Account 只做单命令）：</p>
 * <pre>
 * freeze（冻结） ──成功──▶ captureFreeze（核销，扣减冻结）  = 支付成功
 *        │
 *        └──支付失败──▶ releaseFreeze（解冻，退回可用）   = 支付失败
 * </pre>
 *
 * <p>通用约定：</p>
 * <ul>
 *   <li><b>调用方身份</b>：调用方令牌经 Dubbo attachment 透传，Provider 侧重建上下文；
 *       消费者账户一律按「令牌 userId」定位与校验归属，请求中的 tenantId 仅作定位键，
 *       accountId 即便伪造也会被归属校验拒绝（按账户不存在处理）；</li>
 *   <li><b>幂等</b>：所有写命令以 {@code requestNo} 为幂等键，同键同参重放首次结果，
 *       异参拒绝；RPC 超时/结果未知时以同一 requestNo 重试或用
 *       {@link #queryOperation} 查询确认，禁止更换幂等键重发；</li>
 *   <li><b>结果语义</b>：{@code FundRpcResult.success=false} 表示<b>业务明确失败</b>
 *       （余额不足、状态冲突等，errorCode 携带 53000 段业务码），可安全放弃或换新业务单重试；
 *       Dubbo 调用本身抛异常（超时/网络）时结果<b>未知</b>，调用方须以同一 requestNo 收敛，
 *       不得盲目重发或解冻；</li>
 *   <li><b>冻结口径</b>：同业务单（businessType + businessNo）只允许一笔在途冻结；
 *       核销 / 解冻为 V1 全额口径，金额取冻结记录金额；</li>
 *   <li><b>退款入账</b>：仅退款通道确认成功后由 Pay 发 REFUND_RESULT 事件驱动
 *       （Kafka 消费），不走本契约同步接口，避免「退款已入账但通道实际失败」。</li>
 * </ul>
 */
public interface AccountFundRpcService {

    /**
     * 余额冻结（幂等）：可用余额转冻结，返回冻结号与账户快照。
     *
     * <p>账户按调用方令牌的 userId 定位（消费者用户账户），同业务单已有在途冻结时
     * 幂等返回既有冻结结果。</p>
     *
     * @param request 冻结请求（businessNo 建议为 Pay 支付单号 + "#" + 执行序号）
     */
    FundRpcResult freeze(FundFreezeRpcRequest request);

    /**
     * 冻结资金核销（幂等）：冻结金额全额扣减，支付最终成功。
     *
     * <p>必须以 {@link #freeze} 返回的 accountId 定位；同业务单冻结不存在或已终态
     * 则明确失败。</p>
     */
    FundRpcResult captureFreeze(FundCaptureRpcRequest request);

    /**
     * 冻结资金解冻（幂等）：冻结金额全额退回可用余额，支付明确失败后的回滚。
     */
    FundRpcResult releaseFreeze(FundReleaseRpcRequest request);

    /**
     * 退款入账（幂等）：余额退回消费者账户（可用 + 总额 + 累计收入）。
     *
     * <p>仅供 Pay 退款通道确认成功后的同步补偿调用；常规退款入账走
     * REFUND_RESULT 事件消费。</p>
     *
     * @param request 退款请求（businessNo = Pay 退款单号，requestNo 建议为 "REFUND:" + 退款单号）
     */
    FundRpcResult refund(FundRefundRpcRequest request);

    /**
     * 按幂等键查询资金操作最近一次执行结果（只读，不消耗幂等键）。
     *
     * <p>用于 RPC 结果未知后的同身份确认：status=SUCCESS 时 resultPayload 为
     * 首次成功的命令结果快照（JSON，结构同 {@link FundRpcResult} 的成功载荷）；
     * PROCESSING 表示仍在处理中（可稍后重查）；FAILED 表示明确失败；
     * 未找到返回空 status。</p>
     */
    FundOperationRpcResult queryOperation(FundOperationQueryRpcRequest request);
}
