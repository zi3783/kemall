package com.kemall.trade.order.application.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 支付超时关闭（已并入统一取消引擎）。
 *
 * <p>保留独立入口以兼容超时事件消费者；实际执行委托
 * {@link CancellationApplicationService}（来源=SYSTEM、原因类型=1 超时关闭），
 * 保证用户取消/店铺取消/系统超时共用同一套取消流程。</p>
 */
@Service
@RequiredArgsConstructor
public class OrderTimeoutCloseAppService {

    private final CancellationApplicationService cancellationApplicationService;

    /**
     * 超时关闭入口（Kafka 超时事件驱动）。
     *
     * @return true=已处理（已关闭或无需处理）；异常=释放/关单失败，交由消费者重试
     */
    public boolean closeByTimeout(long tenantId, String orderNo) {
        return cancellationApplicationService.closeByTimeout(tenantId, orderNo);
    }
}
