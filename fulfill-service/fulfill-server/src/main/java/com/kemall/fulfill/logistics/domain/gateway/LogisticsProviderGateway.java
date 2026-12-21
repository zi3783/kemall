package com.kemall.fulfill.logistics.domain.gateway;

import java.util.List;

/**
 * 物流服务商网关端口。
 *
 * <p>V1 提供桩实现（不发真实外网请求）；接入真实服务商时替换实现即可，
 * 应用层只依赖本端口。</p>
 */
public interface LogisticsProviderGateway {

    /**
     * 主动查询包裹轨迹节点（按发生时间升序）。
     *
     * @throws com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException
     *         47034 服务商不可用
     */
    List<LogisticsProviderEvent> query(LogisticsProviderQuery query);

    /**
     * 校验回调签名。
     *
     * @throws com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException
     *         47033 验签失败
     */
    void verifyCallback(String rawBody, String signature);
}
