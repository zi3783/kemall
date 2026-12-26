package com.kemall.marketing.usage.rpc;

import com.kemall.marketing.api.rpc.MarketingBenefitTccAction;
import com.kemall.marketing.usage.application.service.BenefitTccAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.apache.seata.rm.tcc.api.BusinessActionContext;

/**
 * 营销权益锁定 TCC 分支实现。
 *
 * <p>Confirm / Cancel 阶段没有原始请求上下文，业务参数从 BusinessActionContext 中还原。</p>
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class MarketingBenefitTccActionImpl implements MarketingBenefitTccAction {

    private static final String PARAM_TENANT_ID = "tenantId";

    private static final String PARAM_CALCULATION_NO = "calculationNo";

    private static final String PARAM_ORDER_GROUP_NO = "orderGroupNo";

    private final BenefitTccAppService benefitTccAppService;

    @Override
    public boolean tryLock(BusinessActionContext context, long tenantId, String calculationNo, String orderGroupNo) {
        return benefitTccAppService.tryLock(tenantId, calculationNo, orderGroupNo, context.getXid());
    }

    @Override
    public boolean confirmBenefit(BusinessActionContext context) {
        long tenantId = longParam(context, PARAM_TENANT_ID);
        String calculationNo = stringParam(context, PARAM_CALCULATION_NO);
        String orderGroupNo = stringParam(context, PARAM_ORDER_GROUP_NO);
        return benefitTccAppService.confirm(tenantId, calculationNo, orderGroupNo);
    }

    @Override
    public boolean cancelBenefit(BusinessActionContext context) {
        long tenantId = longParam(context, PARAM_TENANT_ID);
        String calculationNo = stringParam(context, PARAM_CALCULATION_NO);
        String orderGroupNo = stringParam(context, PARAM_ORDER_GROUP_NO);
        return benefitTccAppService.cancel(tenantId, calculationNo, orderGroupNo, context.getXid());
    }

    private String stringParam(BusinessActionContext context, String key) {
        Object value = context.getActionContext(key);
        return value == null ? null : String.valueOf(value);
    }

    private long longParam(BusinessActionContext context, String key) {
        Object value = context.getActionContext(key);
        if (value == null) {
            log.warn("[MARKETING][TCC] 上下文缺少参数 key={} xid={}", key, context.getXid());
            return 0L;
        }
        return Long.parseLong(String.valueOf(value));
    }
}
