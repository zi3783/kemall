package com.kemall.marketing.api.rpc;

import org.apache.seata.rm.tcc.api.BusinessActionContext;
import org.apache.seata.rm.tcc.api.BusinessActionContextParameter;
import org.apache.seata.rm.tcc.api.TwoPhaseBusinessAction;

/**
 * 营销权益锁定 TCC 分支契约（供 Trade 下单全局事务调用）。
 *
 * <ul>
 *   <li><b>Try</b>：校验试算快照并预占优惠券（锁定），快照置为已锁定；</li>
 *   <li><b>Confirm</b>：按快照落营销权益使用记录（幂等，不会因业务冲突失败）；</li>
 *   <li><b>Cancel</b>：释放预占的优惠券，快照置为已失效。</li>
 * </ul>
 *
 * <p>fence 模式：空回滚、悬挂、二阶段重试幂等由 Seata 框架的 tcc_fence_log 保证，
 * 业务侧不再自维护并发防护。Try 返回 false 表示快照无效，全局事务应回滚。</p>
 */
public interface MarketingBenefitTccAction {

    @TwoPhaseBusinessAction(name = "marketingBenefitLock", commitMethod = "confirmBenefit",
            rollbackMethod = "cancelBenefit", useTCCFence = true)
    boolean tryLock(BusinessActionContext context,
                    @BusinessActionContextParameter(paramName = "tenantId") long tenantId,
                    @BusinessActionContextParameter(paramName = "calculationNo") String calculationNo,
                    @BusinessActionContextParameter(paramName = "orderGroupNo") String orderGroupNo);

    boolean confirmBenefit(BusinessActionContext context);

    boolean cancelBenefit(BusinessActionContext context);
}
