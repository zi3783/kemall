package com.kemall.trade.order.application.dto;

import com.kemall.trade.order.domain.model.OrderReceiver;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.ordergroup.domain.model.TradeOrderGroup;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 订单草稿（TCC Try 的本地入参，不持久化到 actionContext）。
 *
 * <p>Step 0 数据准备完成后的聚合快照：订单组（独立订单为 null）+
 * 子订单集合（shopId 升序）。Try 阶段整体落库。</p>
 */
@Data
@Builder
public class OrderDraft {

    private Long tenantId;

    private Long userId;

    private String currency;

    /** 订单组；独立订单为 null */
    private TradeOrderGroup group;

    /** 子订单（shopId 升序） */
    private List<TradeOrder> orders;

    private String idempotencyKey;

    /** 请求规范化哈希（操作记录 request_hash） */
    private String requestHash;

    /** 收货地址快照（每个子订单一条，Try 阶段与订单同事务落库） */
    private List<OrderReceiver> receivers;

    /** 结算试算批次号（营销侧快照标识，随订单落库便于追溯） */
    private String calculationNo;
}
