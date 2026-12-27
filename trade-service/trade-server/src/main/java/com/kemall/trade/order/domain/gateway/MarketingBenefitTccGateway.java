package com.kemall.trade.order.domain.gateway;

/**
 * 营销权益锁定 TCC 网关（domain 端口，infra 层 Dubbo 实现）。
 *
 * <p>仅 Try 由交易侧发起；Confirm / Cancel 由 Seata TC 驱动，不经本网关。</p>
 */
public interface MarketingBenefitTccGateway {

    /**
     * TCC Try：按结算试算快照锁定营销权益（优惠券 0→1、快照 0→1）。
     *
     * @param calculationNo 结算试算批次号
     * @param orderGroupNo  营销订单组号（独立订单取订单号）
     * @return true 预占成功；false 快照无效/已过期/组号不符（全局事务应回滚）
     */
    boolean tryLock(long tenantId, String calculationNo, String orderGroupNo);
}
