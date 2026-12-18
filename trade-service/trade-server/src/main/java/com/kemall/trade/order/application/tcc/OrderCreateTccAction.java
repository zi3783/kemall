package com.kemall.trade.order.application.tcc;

import com.kemall.trade.order.application.dto.OrderDraft;
import org.apache.seata.rm.tcc.api.BusinessActionContext;
import org.apache.seata.rm.tcc.api.BusinessActionContextParameter;
import org.apache.seata.rm.tcc.api.LocalTCC;
import org.apache.seata.rm.tcc.api.TwoPhaseBusinessAction;

import java.util.List;

/**
 * 订单创建本地 TCC 分支（TM 同进程，@LocalTCC）。
 *
 * <ul>
 *   <li>Try：本地事务落库（订单组 + 子订单 + 明细 + 优惠 + 操作记录 + 状态日志），
 *       子订单状态 10 待库存；</li>
 *   <li>Confirm：子订单 10 → 20 待支付，写支付超时 outbox 事件（到期自动取消），
 *       操作记录置成功，组聚合回写；</li>
 *   <li>Cancel：子订单 → 60 已取消（保留审计），操作记录置业务拒绝，组聚合回写。</li>
 * </ul>
 *
 * <p>fence 模式：框架处理空回滚/悬挂/二阶段重试幂等（tcc_fence_log，trade_db）。</p>
 */
@LocalTCC
public interface OrderCreateTccAction {

    @TwoPhaseBusinessAction(name = "orderCreateTcc", commitMethod = "confirm",
            rollbackMethod = "cancel", useTCCFence = true)
    boolean tryCreate(BusinessActionContext context,
                      @BusinessActionContextParameter(paramName = "tenantId") long tenantId,
                      @BusinessActionContextParameter(paramName = "orderNos") List<String> orderNos,
                      @BusinessActionContextParameter(paramName = "groupNo") String groupNo,
                      @BusinessActionContextParameter(paramName = "idempotencyKey") String idempotencyKey,
                      OrderDraft draft);

    boolean confirm(BusinessActionContext context);

    boolean cancel(BusinessActionContext context);
}
