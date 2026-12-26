package com.kemall.marketing.api.rpc;

import com.kemall.marketing.api.rpc.dto.CalculationRpcRequest;
import com.kemall.marketing.api.rpc.dto.CalculationRpcResponse;

/**
 * 营销计算 RPC 契约（Dubbo）。
 *
 * <p>租户 / 店铺 / 用户上下文由调用方通过 Dubbo attachment 透传 JWT，Provider 侧重建安全上下文，
 * 不接受调用方在入参中传入租户或用户标识。</p>
 *
 * <p>试算不会锁定优惠券、不占用活动名额，结果有效期由返回的 {@code expiredAt} 声明。</p>
 */
public interface CalculationRpcService {

    /**
     * 执行营销试算（供购物车结算预览、下单前试算使用）。
     */
    CalculationRpcResponse calculate(CalculationRpcRequest request);

    /**
     * 按试算批次号查询试算结果（仅允许查询本人试算结果）。
     */
    CalculationRpcResponse getByCalculationNo(String calculationNo);
}
