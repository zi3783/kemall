package com.kemall.trade.order.application.service;

import com.kemall.pay.api.rpc.dto.ExecutePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.PaymentAttemptRpcInfo;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.PayGateway;
import com.kemall.trade.order.domain.model.OrderPaymentRecord;
import com.kemall.trade.order.domain.model.OrderStatus;
import com.kemall.trade.order.domain.model.PaymentRecordStatus;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * C 端发起支付应用服务。
 *
 * <p>按本地支付记录状态分派，并发/连点由幂等键 {@code PAYINIT:{orderNo}:{attemptNo}} 收敛：</p>
 * <ul>
 *   <li>8 支付单创建中（或支付单号为空）→ 拒绝，稍后重试（占位由 PAYMENT_CREATED 事件毫秒级终结）；</li>
 *   <li>0 待支付 → Pay {@code executePayment}；</li>
 *   <li>4 失败 → Pay {@code repayPayment}（新建 attempt max+1）；</li>
 *   <li>1 支付中 → 直接返回处理中，不重复发起；</li>
 *   <li>其余终态 → 拒绝。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayInitiateAppService {

    /** 未选择支付方式时的执行适配器占位值（桩通道） */
    private static final String DEFAULT_PROVIDER_TYPE = "STUB";

    /** 余额支付方式（payment_method） */
    private static final String PAYMENT_METHOD_BALANCE = "BALANCE";

    /** 余额支付通道类型（pay 侧账户通道） */
    private static final String PROVIDER_TYPE_ACCOUNT = "ACCOUNT";

    private final OrderRepository orderRepository;

    private final PayGateway payGateway;

    /**
     * 发起支付（幂等）。
     *
     * @param paymentMethod 用户选择的支付方式：BALANCE 映射为账户通道（ACCOUNT），
     *                      其余原样作为通道类型透传（未接通通道由桩兜底）；空则 STUB
     */
    public PaymentAttemptRpcInfo initiate(long tenantId, long userId, String orderNo, String paymentMethod) {
        TradeOrder order = orderRepository.findByOrderNo(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        if (!Objects.equals(order.getUserId(), userId)) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_OWNERSHIP_INVALID,
                    Map.of("orderNo", orderNo));
        }
        if (order.getStatus() != OrderStatus.AWAITING_PAYMENT) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_NOT_PAYABLE,
                    Map.of("orderNo", orderNo, "orderStatus", order.getStatus().code()));
        }
        OrderPaymentRecord record = latestPaymentRecord(order);
        PaymentRecordStatus status = record.getPaymentStatus();
        String paymentNo = record.getPaymentNo();
        if (status == PaymentRecordStatus.CREATE_PENDING
                || paymentNo == null || paymentNo.isBlank()) {
            // 支付单仍在创建中：由 PAYMENT_CREATED 事件终结占位，无需时间窗口判断
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_CREATING,
                    Map.of("orderNo", orderNo));
        }
        int attemptNo = record.getPaymentAttemptNo() == null ? 1 : record.getPaymentAttemptNo();
        String providerType = resolveProviderType(paymentMethod);

        if (status == PaymentRecordStatus.CHARGING) {
            // 已在处理中：直接返回当前状态，不重复向通道发起（避免重复扣款）
            return inFlightInfo(paymentNo, attemptNo);
        }
        if (status == PaymentRecordStatus.FAILED) {
            return payGateway.repayPayment("PAYINIT:" + orderNo + ":" + attemptNo, paymentNo,
                    providerType, paymentMethod);
        }
        if (status != PaymentRecordStatus.UNPAID) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_NOT_PAYABLE,
                    Map.of("orderNo", orderNo, "paymentStatus", status.code()));
        }
        ExecutePaymentRpcRequest request = new ExecutePaymentRpcRequest();
        request.setPaymentNo(paymentNo);
        request.setAttemptNo(attemptNo);
        request.setProviderType(providerType);
        request.setPaymentMethod(paymentMethod);
        PaymentAttemptRpcInfo info = payGateway.executePayment(
                "PAYINIT:" + orderNo + ":" + attemptNo, request);
        log.info("[TRACE][PAY] C 端发起支付 orderNo={} paymentNo={} attemptNo={} paymentMethod={} attemptStatus={} paymentStatus={}",
                orderNo, paymentNo, attemptNo, paymentMethod,
                info == null ? null : info.getAttemptStatus(),
                info == null ? null : info.getPaymentStatus());
        return info;
    }

    /**
     * 支付方式 → 通道类型：BALANCE → ACCOUNT（账户余额通道）；其余原样透传；空则 STUB。
     */
    private String resolveProviderType(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) {
            return DEFAULT_PROVIDER_TYPE;
        }
        String trimmed = paymentMethod.trim();
        return PAYMENT_METHOD_BALANCE.equals(trimmed) ? PROVIDER_TYPE_ACCOUNT : trimmed;
    }

    /**
     * 支付中占位响应（本地投影；Pay 侧字典 1 与本侧 1 语义一致，均为处理中）。
     */
    private PaymentAttemptRpcInfo inFlightInfo(String paymentNo, int attemptNo) {
        PaymentAttemptRpcInfo info = new PaymentAttemptRpcInfo();
        info.setPaymentNo(paymentNo);
        info.setAttemptNo(attemptNo);
        info.setAttemptStatus(1);
        info.setPaymentStatus(1);
        return info;
    }

    private OrderPaymentRecord latestPaymentRecord(TradeOrder order) {
        List<OrderPaymentRecord> records = order.getPaymentRecords() == null
                ? List.of() : order.getPaymentRecords();
        return records.stream()
                .max(Comparator.comparingInt(r -> r.getPaymentAttemptNo() == null ? 0 : r.getPaymentAttemptNo()))
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_RECORD_INVALID,
                        Map.of("orderNo", String.valueOf(order.getOrderNo()))));
    }
}
