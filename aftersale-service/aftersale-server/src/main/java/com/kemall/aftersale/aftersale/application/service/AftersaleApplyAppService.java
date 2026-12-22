package com.kemall.aftersale.aftersale.application.service;

import com.kemall.aftersale.aftersale.application.dto.AftersaleApplyCommand;
import com.kemall.aftersale.aftersale.application.support.AftersaleOperationGate;
import com.kemall.aftersale.aftersale.controller.dto.AftersaleApplyResp;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.gateway.TradeAftersaleGateway;
import com.kemall.aftersale.aftersale.domain.model.AftersaleOrder;
import com.kemall.aftersale.aftersale.domain.model.AftersaleType;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleOrderRepository;
import com.kemall.aftersale.operation.domain.model.AftersaleOperation;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.trade.api.rpc.dto.AfterSaleLockLineRpc;
import com.kemall.trade.api.rpc.dto.AfterSaleLockRpcRequest;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotItemRpc;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotRpc;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 售后申请应用服务（消费者端）。
 *
 * <p>编排顺序（跨服务事务边界）：</p>
 * <ol>
 *   <li>幂等裁决占位（独立事务先提交，aftersaleNo 固化）；</li>
 *   <li>Trade 快照（只读 RPC）：归属校验 + 明细余量预检；</li>
 *   <li>Trade 数量预留（幂等按 aftersaleNo，跨服务累计防并发以 Trade 行锁为准）；</li>
 *   <li>本地事务建单 + 日志 + Outbox 事件（与幂等成功标记同一事务）；</li>
 *   <li>明确失败时独立事务落失败结论；系统失败保留处理中占位，可接管重试。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AftersaleApplyAppService {

    /** 单次申请明细上限（批量约定 ≤ 100） */
    private static final int MAX_ITEMS = 100;

    /** Trade 预留幂等键前缀（与 aftersaleNo 绑定，跨请求稳定） */
    private static final String LOCK_KEY_PREFIX = "AFTERSALE-LOCK:";

    private final AftersaleOperationGate operationGate;

    private final TradeAftersaleGateway tradeAftersaleGateway;

    private final AftersaleApplyTxService applyTxService;

    private final AftersaleOrderRepository orderRepository;

    /**
     * 申请售后（幂等：同键同参重放返回首执结果，同键异参拒绝）。
     */
    public AftersaleApplyResp apply(AftersaleApplyCommand command) {
        validate(command);
        AftersaleOperationGate.Outcome outcome = operationGate.prepare(command.tenantId(),
                command.shopId(), AftersaleOperation.TYPE_APPLY, command.idempotencyKey(),
                command.requestHash(), OperatorType.CONSUMER, command.userId());

        if (outcome.decision() == AftersaleOperationGate.Decision.REPLAY) {
            return replay(command.tenantId(), outcome.aftersaleNo());
        }

        try {
            // Trade 快照（只读）：归属与余量预检
            AfterSaleSnapshotRpc snapshot = tradeAftersaleGateway.snapshot(
                    command.tenantId(), command.shopId(), command.orderNo());
            assertOwnership(snapshot, command);
            assertItemsAvailable(snapshot, command);

            // Trade 预留（幂等按 aftersaleNo）：跨请求余量由 Trade 明细行锁保证
            tradeAftersaleGateway.lockQuantity(LOCK_KEY_PREFIX + outcome.aftersaleNo(),
                    lockRequest(command, outcome.aftersaleNo(), snapshot));

            return applyTxService.persist(command, outcome.aftersaleNo(), snapshot,
                    outcome.operation().getId());
        } catch (AftersaleBusinessException e) {
            // 明确业务失败：独立事务落失败结论后原样抛出
            operationGate.markFailed(outcome.operation().getId(), String.valueOf(e.getCode()),
                    e.getMessage());
            throw e;
        }
    }

    // ------------------------------------------------------------------
    // 校验
    // ------------------------------------------------------------------

    private void validate(AftersaleApplyCommand command) {
        // 消费者令牌不携带租户/店铺：tenantId、shopId 由调用方传入，缺失/非法直接拒绝
        if (command.tenantId() <= 0) {
            throw new BusinessException(ErrorCodes.TENANT_REQUIRED);
        }
        if (command.shopId() <= 0) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "shopId required"));
        }
        if (command.orderNo() == null || command.orderNo().isBlank()
                || command.reasonCode() == null || command.reasonCode().isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "orderNo/reasonCode required"));
        }
        if (AftersaleType.fromCode(command.type()) == null) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("type", String.valueOf(command.type())));
        }
        List<AftersaleApplyCommand.Item> items = command.items();
        if (items == null || items.isEmpty() || items.size() > MAX_ITEMS) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "items 1..100 required"));
        }
        HashSet<Long> seen = new HashSet<>();
        for (AftersaleApplyCommand.Item item : items) {
            if (item.orderItemId() <= 0 || item.quantity() <= 0 || !seen.add(item.orderItemId())) {
                throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                        Map.of("orderItemId", String.valueOf(item.orderItemId())));
            }
        }
    }

    /**
     * 归属校验：订单所属租户/店铺与请求一致，且订单所有者是当前登录消费者。
     */
    private void assertOwnership(AfterSaleSnapshotRpc snapshot, AftersaleApplyCommand command) {
        if (snapshot.getTenantId() == null || snapshot.getTenantId() != command.tenantId()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_OWNERSHIP_INVALID,
                    Map.of("orderNo", command.orderNo(),
                            "tenantId", String.valueOf(command.tenantId())));
        }
        if (snapshot.getUserId() == null || !snapshot.getUserId().equals(command.userId())) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_OWNERSHIP_INVALID,
                    Map.of("orderNo", command.orderNo(), "userId", String.valueOf(command.userId())));
        }
        if (snapshot.getShopId() == null || !snapshot.getShopId().equals(command.shopId())) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_OWNERSHIP_INVALID,
                    Map.of("orderNo", command.orderNo(), "shopId", String.valueOf(command.shopId())));
        }
    }

    /**
     * 余量预检：申请行必须命中快照明细且不超可售后余量（Trade 锁行后仍会终审）。
     */
    private void assertItemsAvailable(AfterSaleSnapshotRpc snapshot, AftersaleApplyCommand command) {
        Map<Long, AfterSaleSnapshotItemRpc> byOrderItemId = snapshot.getItems().stream()
                .collect(Collectors.toMap(AfterSaleSnapshotItemRpc::getOrderItemId, Function.identity()));
        for (AftersaleApplyCommand.Item line : command.items()) {
            AfterSaleSnapshotItemRpc item = byOrderItemId.get(line.orderItemId());
            if (item == null) {
                throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_ITEM_INVALID,
                        Map.of("orderItemId", String.valueOf(line.orderItemId())));
            }
            Long available = item.getAfterSaleAvailableQuantity();
            if (available == null || line.quantity() > available) {
                throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_QUANTITY_EXCEEDED,
                        Map.of("orderItemId", String.valueOf(line.orderItemId()),
                                "requested", String.valueOf(line.quantity()),
                                "available", String.valueOf(available)));
            }
        }
    }

    private AfterSaleLockRpcRequest lockRequest(AftersaleApplyCommand command, String aftersaleNo,
                                                AfterSaleSnapshotRpc snapshot) {
        // skuId 以 Trade 快照为准，lock 请求携带快照 SKU 冗余校验
        Map<Long, AfterSaleSnapshotItemRpc> byOrderItemId = snapshot.getItems().stream()
                .collect(Collectors.toMap(AfterSaleSnapshotItemRpc::getOrderItemId, Function.identity()));
        List<AfterSaleLockLineRpc> lines = new ArrayList<>(command.items().size());
        for (AftersaleApplyCommand.Item line : command.items()) {
            AfterSaleSnapshotItemRpc item = byOrderItemId.get(line.orderItemId());
            AfterSaleLockLineRpc lockLine = new AfterSaleLockLineRpc();
            lockLine.setOrderItemId(line.orderItemId());
            lockLine.setSkuId(item == null ? null : item.getSkuId());
            lockLine.setQuantity(line.quantity());
            lines.add(lockLine);
        }
        AfterSaleLockRpcRequest request = new AfterSaleLockRpcRequest();
        request.setTenantId(command.tenantId());
        request.setShopId(command.shopId());
        request.setOrderNo(command.orderNo());
        request.setAftersaleNo(aftersaleNo);
        request.setLines(lines);
        return request;
    }

    // ------------------------------------------------------------------
    // 重放
    // ------------------------------------------------------------------

    private AftersaleApplyResp replay(long tenantId, String aftersaleNo) {
        AftersaleOrder order = orderRepository.findByAftersaleNo(tenantId, aftersaleNo)
                .orElseThrow(() -> new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_NOT_FOUND,
                        Map.of("aftersaleNo", String.valueOf(aftersaleNo))));
        log.info("[AFTERSALE] 售后申请幂等重放 aftersaleNo={}", aftersaleNo);
        return applyTxService.toResp(order);
    }
}
