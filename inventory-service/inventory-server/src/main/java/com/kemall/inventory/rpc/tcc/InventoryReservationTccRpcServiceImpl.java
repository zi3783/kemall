package com.kemall.inventory.rpc.tcc;

import com.kemall.inventory.api.dto.reservation.ReserveOrderLine;
import com.kemall.inventory.api.dto.reservation.ReserveStockRequest;
import com.kemall.inventory.api.rpc.dto.ReservationItemRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveStockRpcRequest;
import com.kemall.inventory.api.rpc.tcc.InventoryReservationTccRpcService;
import com.kemall.inventory.api.dto.reservation.ReservationInfo;
import com.kemall.inventory.reservation.application.service.ReservationCommandAppService;
import com.kemall.inventory.reservation.domain.exception.ReservationBusinessException;
import com.kemall.inventory.reservation.domain.exception.ReservationErrorCode;
import com.kemall.inventory.stock.domain.gateway.ShopTenancyGateway;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.apache.seata.rm.tcc.api.BusinessActionContext;
import org.apache.seata.rm.tcc.api.TwoPhaseBusinessAction;

/**
 * 库存预占 TCC 分支 Provider。
 *
 * <p>fence 模式（useTCCFence=true）：空回滚、悬挂、二阶段重试幂等由 Seata 框架
 * 在本地事务内处理（tcc_fence_log），业务代码不做手工防护；Confirm/Cancel 业务方法
 * 的 @Transactional(REQUIRED) 加入 fence 拦截器开启的事务，与 fence 记录同库同事务。</p>
 *
 * <p>二阶段定位参数（tenantId/shopId/orderNo/idempotencyKey）来自 Try 入参的
 * {@code @BusinessActionContextParameter} 持久化，不依赖 Try 的返回值。</p>
 */
@DubboService
@RequiredArgsConstructor
public class InventoryReservationTccRpcServiceImpl implements InventoryReservationTccRpcService {

    private final ShopTenancyGateway shopTenancyGateway;

    private final ReservationCommandAppService reservationCommandAppService;

    @Override
    @TwoPhaseBusinessAction(name = "inventoryReserveTcc", commitMethod = "confirmReserve",
            rollbackMethod = "cancelReserve", useTCCFence = true)
    public ReservationRpcInfo tryReserve(BusinessActionContext context, long tenantId, long shopId,
                                         String orderNo, String idempotencyKey, ReserveStockRpcRequest request) {
        if (request == null || request.getOrderNo() == null || !request.getOrderNo().equals(orderNo)) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_REQUEST_INVALID);
        }
        shopTenancyGateway.assertShopOperable(tenantId, shopId);
        ReserveStockRequest req = new ReserveStockRequest();
        req.setOrderNo(orderNo);
        req.setExpireAt(request.getExpireAt());
        req.setLines(request.getLines() == null ? null :
                request.getLines().stream().map(this::toOrderLine).toList());
        return toRpcInfo(reservationCommandAppService.reserveFrozen(tenantId, shopId, idempotencyKey, req));
    }

    @Override
    public boolean confirmReserve(BusinessActionContext context) {
        long tenantId = longParam(context, "tenantId");
        long shopId = longParam(context, "shopId");
        String orderNo = stringParam(context, "orderNo");
        reservationCommandAppService.confirmFrozen(tenantId, shopId, orderNo);
        return true;
    }

    @Override
    public boolean cancelReserve(BusinessActionContext context) {
        long tenantId = longParam(context, "tenantId");
        long shopId = longParam(context, "shopId");
        String orderNo = stringParam(context, "orderNo");
        String idempotencyKey = stringParam(context, "idempotencyKey");
        // 与 Try 的幂等键区分；fence 保证 Cancel 重试幂等，此处键仅用于操作记录追溯
        reservationCommandAppService.cancelFrozen(tenantId, shopId,
                idempotencyKey + ":TCC-CANCEL", orderNo);
        return true;
    }

    private long longParam(BusinessActionContext context, String name) {
        Object value = context.getActionContext(name);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value != null) {
            return Long.parseLong(value.toString());
        }
        throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_REQUEST_INVALID);
    }

    private String stringParam(BusinessActionContext context, String name) {
        Object value = context.getActionContext(name);
        if (value == null) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_REQUEST_INVALID);
        }
        return value.toString();
    }

    private ReserveOrderLine toOrderLine(com.kemall.inventory.api.rpc.dto.ReserveOrderLineRpc rpc) {
        ReserveOrderLine line = new ReserveOrderLine();
        line.setOrderLineNo(rpc.getOrderLineNo());
        line.setSkuId(rpc.getSkuId());
        line.setQuantity(rpc.getQuantity());
        return line;
    }

    private ReservationRpcInfo toRpcInfo(ReservationInfo info) {
        return ReservationRpcInfo.builder()
                .id(info.getId())
                .tenantId(info.getTenantId())
                .shopId(info.getShopId())
                .reservationNo(info.getReservationNo())
                .orderNo(info.getOrderNo())
                .status(info.getStatus())
                .expireAt(info.getExpireAt())
                .reservedAt(info.getReservedAt())
                .deductedAt(info.getDeductedAt())
                .releasedAt(info.getReleasedAt())
                .expiredAt(info.getExpiredAt())
                .createdAt(info.getCreatedAt())
                .items(info.getItems() == null ? null : info.getItems().stream().map(this::toRpcInfo).toList())
                .build();
    }

    private ReservationItemRpcInfo toRpcInfo(com.kemall.inventory.api.dto.reservation.ReservationItemInfo item) {
        return ReservationItemRpcInfo.builder()
                .id(item.getId())
                .orderLineNo(item.getOrderLineNo())
                .stockId(item.getStockId())
                .skuId(item.getSkuId())
                .warehouseId(item.getWarehouseId())
                .shopId(item.getShopId())
                .quantity(item.getQuantity())
                .createdAt(item.getCreatedAt())
                .build();
    }
}
