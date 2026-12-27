package com.kemall.trade.order.domain.gateway;

import com.kemall.trade.order.domain.model.marketing.MarketingCalculation;
import com.kemall.trade.order.domain.model.marketing.MarketingCalculationCommand;

/**
 * 营销试算网关（domain 端口，infra 层 Dubbo 实现）。
 *
 * <p>结算阶段调用 {@link #calculate} 生成并落营销试算快照；下单阶段调用
 * {@link #getByCalculationNo} 直接查询快照（下单不做试算）。</p>
 */
public interface MarketingBenefitGateway {

    /**
     * 执行营销试算（结算时调用，营销侧落 PREVIEW 快照，10 分钟过期）。
     */
    MarketingCalculation calculate(MarketingCalculationCommand command);

    /**
     * 按试算批次号查询试算结果（营销侧强校验归属当前用户，越权按不存在处理）。
     */
    MarketingCalculation getByCalculationNo(String calculationNo);
}
