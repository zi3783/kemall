package com.kemall.inventory.reservation.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.inventory.api.dto.reservation.ReserveOrderLine;
import com.kemall.inventory.api.dto.reservation.ReserveStockRequest;
import com.kemall.inventory.api.dto.reservation.ReservationInfo;
import com.kemall.inventory.api.dto.reservation.ReservationItemInfo;
import com.kemall.inventory.reservation.domain.exception.ReservationBusinessException;
import com.kemall.inventory.reservation.domain.exception.ReservationErrorCode;
import com.kemall.inventory.reservation.domain.model.AllocationCandidate;
import com.kemall.inventory.reservation.domain.model.AllocationStrategy;
import com.kemall.inventory.reservation.domain.model.ReservationStatus;
import com.kemall.inventory.reservation.domain.model.StockAllocation;
import com.kemall.inventory.reservation.domain.model.StockReservation;
import com.kemall.inventory.reservation.domain.model.StockReservationItem;
import com.kemall.inventory.reservation.domain.repository.ReservationItemRepository;
import com.kemall.inventory.reservation.domain.repository.ReservationRepository;
import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;
import com.kemall.inventory.stock.domain.gateway.ProductCatalogGateway;
import com.kemall.inventory.stock.domain.model.InventoryStock;
import com.kemall.inventory.stock.domain.model.SkuOwnershipView;
import com.kemall.inventory.stock.domain.model.StockKey;
import com.kemall.inventory.stock.domain.repository.StockRepository;
import com.kemall.inventory.stock.domain.service.StockDomainService;
import com.kemall.inventory.stock.log.domain.model.StockLog;
import com.kemall.inventory.stock.operation.application.service.StockOperationAppService;
import com.kemall.inventory.stock.operation.application.service.StockOperationAppService.OperationOutcome;
import com.kemall.inventory.stock.operation.application.service.StockOperationAppService.OperationRef;
import com.kemall.inventory.stock.operation.domain.model.OperationType;
import com.kemall.inventory.warehouse.domain.model.ShopWarehouseView;
import com.kemall.inventory.warehouse.domain.repository.ShopWarehouseBindingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 预占命令应用服务：预占（all-or-nothing）、扣减、释放、过期。
 *
 * <p>并发策略：预占按 {@code StockKey} 稳定顺序加行锁后执行原子条件 UPDATE；
 * 扣减 / 释放 / 过期先锁预占主记录串行化状态迁移，再按原始分配明细快照
 * （不重查当前绑定，不变量 #8）以稳定顺序执行原子更新。全部变更与状态更新在同一事务。</p>
 */
@Service
@RequiredArgsConstructor
public class ReservationCommandAppService {

    /** 订单行上限 */
    private static final int ORDER_LINE_LIMIT = 100;

    /** 单次预注明细上限（行 × 仓拆分），防 OOM */
    private static final int RESERVATION_ITEM_LIMIT = 500;

    /** 默认预占时长（分钟） */
    private static final int DEFAULT_EXPIRE_MINUTES = 30;

    private final ReservationRepository reservationRepository;

    private final ReservationItemRepository itemRepository;

    private final StockRepository stockRepository;

    private final ShopWarehouseBindingRepository bindingRepository;

    private final ProductCatalogGateway productCatalogGateway;

    private final StockOperationAppService operationAppService;

    /**
     * 创建预占（all-or-nothing）：任一行可用量不足则整体失败，无部分预占。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReservationInfo reserve(long tenantId, long shopId, String idempotencyKey,
                                   ReserveStockRequest request) {
        requireShop(shopId);
        validateReserveRequest(request);
        return operationAppService.execute(tenantId, shopId, idempotencyKey,
                OperationType.RESERVE, request, request.getOrderNo(), ReservationInfo.class,
                ref -> doReserve(tenantId, shopId, request, ReservationStatus.RESERVED, ref));
    }

    // -------------------- TCC 三阶段（下单全局事务） --------------------

    /**
     * TCC Try：冻结库存（all-or-nothing）。与既有预占相同的分配与原子更新逻辑，
     * 差异仅在落库状态为 FROZEN(0)；reserved_qty 在 Try 阶段即被占用。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReservationInfo reserveFrozen(long tenantId, long shopId, String idempotencyKey,
                                         ReserveStockRequest request) {
        requireShop(shopId);
        validateReserveRequest(request);
        return operationAppService.execute(tenantId, shopId, idempotencyKey,
                OperationType.RESERVE, request, request.getOrderNo(), ReservationInfo.class,
                ref -> doReserve(tenantId, shopId, request, ReservationStatus.FROZEN, ref));
    }

    /**
     * TCC Confirm：完成预占（FROZEN → RESERVED），不触碰库存数量。
     *
     * <p>幂等：已是 RESERVED 直接返回；fence 框架负责二阶段重试与空回滚/悬挂防护。
     * REQUIRED 传播加入 fence 拦截器开启的事务，与 fence 占位记录同一本地事务。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public ReservationInfo confirmFrozen(long tenantId, long shopId, String orderNo) {
        StockReservation reservation = reservationRepository.findByOrderNoForUpdate(tenantId, shopId, orderNo)
                .orElseThrow(() -> new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
        if (reservation.getStatus() == ReservationStatus.RESERVED) {
            return toInfo(reservation,
                    itemRepository.findByReservationId(tenantId, reservation.getId()));
        }
        reservation.confirm();
        reservationRepository.update(reservation);
        return toInfo(reservation, itemRepository.findByReservationId(tenantId, reservation.getId()));
    }

    /**
     * TCC Cancel：解冻（FROZEN → RELEASED），按冻结明细快照回减 reserved_qty。
     *
     * <p>幂等键与 Try 区分（追加 {@code :TCC-CANCEL} 后缀），fence 负责重试与悬挂防护；
     * 已是 RELEASED 时直接返回既有结果。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public ReservationInfo cancelFrozen(long tenantId, long shopId, String idempotencyKey, String orderNo) {
        requireShop(shopId);
        return operationAppService.execute(tenantId, shopId, idempotencyKey,
                OperationType.RELEASE, orderNo, orderNo, ReservationInfo.class,
                ref -> doCancelFrozen(tenantId, shopId, orderNo, ref));
    }

    /**
     * 预占扣减：按原始分配明细同时减少实物与预占。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReservationInfo deduct(long tenantId, long shopId, String idempotencyKey, String reservationNo) {
        return transition(tenantId, shopId, idempotencyKey, reservationNo, OperationType.DEDUCT);
    }

    /**
     * 预占释放：按原始分配明细释放预占量。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReservationInfo release(long tenantId, long shopId, String idempotencyKey, String reservationNo) {
        return transition(tenantId, shopId, idempotencyKey, reservationNo, OperationType.RELEASE);
    }

    /**
     * 预占过期释放：与释放相同的库存效果，状态迁移为 EXPIRED。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReservationInfo expire(long tenantId, long shopId, String idempotencyKey, String reservationNo) {
        return transition(tenantId, shopId, idempotencyKey, reservationNo, OperationType.EXPIRE);
    }

    // -------------------- 补偿入库（已支付订单退款后） --------------------

    /**
     * 补偿入库行（应用层入参，避免领域/应用层依赖 RPC DTO）。
     */
    public record CompensateLine(long skuId, long quantity) {
    }

    /**
     * 按订单补偿入库：以该订单预占明细的仓库分配快照定位仓库，
     * 只累加实物在库（on_hand），不触碰预占量、不迁移预占状态。
     *
     * <p>前置条件：预占状态必须为 DEDUCTED（已扣减），否则拒绝（44071），
     * 避免未扣减订单被补偿导致库存虚增。幂等由库存操作幂等键保证。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void compensateInbound(long tenantId, long shopId, String idempotencyKey,
                                  String orderNo, List<CompensateLine> lines) {
        requireShop(shopId);
        if (orderNo == null || orderNo.isBlank()) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_REQUEST_INVALID);
        }
        if (lines == null || lines.isEmpty() || lines.size() > ORDER_LINE_LIMIT) {
            throw new ReservationBusinessException(ReservationErrorCode.COMPENSATION_QUANTITY_INVALID);
        }
        List<CompensateLine> sorted = lines.stream()
                .sorted(Comparator.comparingLong(CompensateLine::skuId))
                .toList();
        operationAppService.execute(tenantId, shopId, idempotencyKey,
                OperationType.INBOUND, sorted, orderNo, Map.class,
                ref -> doCompensate(tenantId, shopId, orderNo, sorted, ref));
    }

    private OperationOutcome doCompensate(long tenantId, long shopId, String orderNo,
                                          List<CompensateLine> lines, OperationRef ref) {
        StockReservation reservation = reservationRepository.findByOrderNoForUpdate(tenantId, shopId, orderNo)
                .orElseThrow(() -> new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
        if (reservation.getStatus() != ReservationStatus.DEDUCTED) {
            throw new ReservationBusinessException(ReservationErrorCode.COMPENSATION_STATUS_INVALID);
        }
        List<StockReservationItem> items = itemRepository.findByReservationId(tenantId, reservation.getId());
        Map<Long, List<StockReservationItem>> itemsBySku = new HashMap<>();
        for (StockReservationItem item : items) {
            itemsBySku.computeIfAbsent(item.getSkuId(), k -> new ArrayList<>()).add(item);
        }
        // 同 SKU 多仓按 warehouseId 升序消耗（稳定顺序，便于对账复现）
        itemsBySku.values().forEach(list -> list.sort(
                Comparator.comparingLong(i -> i.getWarehouseId() == null ? 0L : i.getWarehouseId())));

        TreeMap<StockKey, Long> qtyByKey = new TreeMap<>();
        long totalQuantity = 0;
        for (CompensateLine line : lines) {
            List<StockReservationItem> skuItems = itemsBySku.get(line.skuId());
            long available = skuItems == null ? 0
                    : skuItems.stream().mapToLong(StockReservationItem::getQuantity).sum();
            if (skuItems == null || line.quantity() <= 0 || line.quantity() > available) {
                throw new ReservationBusinessException(ReservationErrorCode.COMPENSATION_QUANTITY_INVALID,
                        Map.of("skuId", String.valueOf(line.skuId()),
                                "requested", line.quantity(), "available", available));
            }
            long remaining = line.quantity();
            for (StockReservationItem item : skuItems) {
                if (remaining <= 0) {
                    break;
                }
                long take = Math.min(remaining, item.getQuantity());
                StockKey key = new StockKey(tenantId,
                        item.getShopId() == null ? 0L : item.getShopId(),
                        item.getSkuId(), item.getWarehouseId());
                qtyByKey.merge(key, take, Long::sum);
                remaining -= take;
            }
            totalQuantity += line.quantity();
        }

        List<StockLog> logs = new ArrayList<>(qtyByKey.size());
        for (Map.Entry<StockKey, Long> entry : qtyByKey.entrySet()) {
            StockKey key = entry.getKey();
            long qty = entry.getValue();
            InventoryStock before = stockRepository.findForUpdate(key)
                    .orElseThrow(() -> new ReservationBusinessException(ReservationErrorCode.COMPENSATION_FAILED));
            int rows = stockRepository.inboundByQty(key, qty);
            if (rows == 0) {
                throw new ReservationBusinessException(ReservationErrorCode.COMPENSATION_FAILED,
                        Map.of("skuId", String.valueOf(key.skuId()),
                                "warehouseId", String.valueOf(key.warehouseId())));
            }
            long beforeOnHand = before.getOnHandQty() == null ? 0 : before.getOnHandQty();
            long reserved = before.getReservedQty() == null ? 0 : before.getReservedQty();
            logs.add(StockLog.builder()
                    .tenantId(tenantId)
                    .shopId(shopId)
                    .stockShopId(key.shopId())
                    .operationId(ref.id())
                    .operationNo(ref.operationNo())
                    .skuId(key.skuId())
                    .warehouseId(key.warehouseId())
                    .bizType(OperationType.INBOUND.name())
                    .bizNo(orderNo)
                    .operationType(OperationType.INBOUND.name())
                    .changeOnHand(qty)
                    .changeReserved(0L)
                    .beforeOnHand(beforeOnHand)
                    .afterOnHand(beforeOnHand + qty)
                    .beforeReserved(reserved)
                    .afterReserved(reserved)
                    .build());
        }

        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("orderNo", orderNo);
        snapshot.put("totalQuantity", totalQuantity);
        return new OperationOutcome(snapshot, logs);
    }

    // -------------------- 预占 --------------------

    private void validateReserveRequest(ReserveStockRequest request) {
        List<ReserveOrderLine> lines = request.getLines();
        if (lines == null || lines.isEmpty() || lines.size() > ORDER_LINE_LIMIT) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_LINES_TOO_LARGE);
        }
        Set<String> lineSkuKeys = new HashSet<>();
        for (ReserveOrderLine line : lines) {
            if (line.getQuantity() == null || line.getQuantity() <= 0) {
                throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_QTY_INVALID);
            }
            // 同一行号 + 同一 SKU 重复会破坏明细唯一键，提前拒绝
            String lineSkuKey = line.getOrderLineNo() + ":" + line.getSkuId();
            if (!lineSkuKeys.add(lineSkuKey)) {
                throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_QTY_INVALID);
            }
        }
    }

    private OperationOutcome doReserve(long tenantId, long shopId, ReserveStockRequest request,
                                       ReservationStatus initialStatus, OperationRef ref) {
        // 1. 过期时间
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expireAt = request.getExpireAt() == null
                ? now.plusMinutes(DEFAULT_EXPIRE_MINUTES) : request.getExpireAt();
        if (!expireAt.isAfter(now)) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_EXPIRE_INVALID);
        }

        // 2. 店铺可用仓库（绑定启用 + 仓库启用）
        List<ShopWarehouseView> warehouses = bindingRepository.findAvailable(tenantId, shopId);
        if (warehouses.isEmpty()) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_AVAILABLE_INSUFFICIENT);
        }

        // 3. 候选库存（单条 IN SQL），按"仓库归属=库存归属"配对
        List<Long> skuIds = request.getLines().stream().map(ReserveOrderLine::getSkuId).distinct().toList();
        List<Long> warehouseIds = warehouses.stream().map(ShopWarehouseView::warehouseId).distinct().toList();
        Map<Long, ShopWarehouseView> viewByWarehouse = new HashMap<>();
        for (ShopWarehouseView view : warehouses) {
            viewByWarehouse.put(view.warehouseId(), view);
        }
        Map<Long, List<AllocationCandidate>> candidatesBySku = buildCandidates(
                tenantId, skuIds, warehouseIds, viewByWarehouse);

        // 4. 分配（纯计算，店铺自有仓优先；不足整体失败）
        List<AllocationStrategy.AllocationLine> lines = request.getLines().stream()
                .map(l -> new AllocationStrategy.AllocationLine(
                        l.getOrderLineNo(), l.getSkuId(), l.getQuantity()))
                .toList();
        List<StockAllocation> allocations = AllocationStrategy.allocate(lines, candidatesBySku);
        if (allocations.size() > RESERVATION_ITEM_LIMIT) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_LINES_TOO_LARGE);
        }

        // 5. SKU 归属校验（fail-close，按实际分配的库存归属校验）
        assertAllocatedSkuUsable(allocations, tenantId, shopId);

        // 6. 聚合到库存坐标并按 StockKey 稳定排序
        TreeMap<StockKey, Long> qtyByKey = aggregateByStockKey(tenantId, allocations);

        // 7. 稳定顺序加行锁 + 原子预占更新 + 组装流水
        List<StockLog> logs = new ArrayList<>(qtyByKey.size());
        for (Map.Entry<StockKey, Long> entry : qtyByKey.entrySet()) {
            StockKey key = entry.getKey();
            long qty = entry.getValue();
            InventoryStock before = stockRepository.findForUpdate(key)
                    .orElseThrow(() -> new ReservationBusinessException(
                            ReservationErrorCode.RESERVATION_AVAILABLE_INSUFFICIENT));
            int rows = stockRepository.reserveByQty(key, qty);
            if (rows == 0) {
                throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_AVAILABLE_INSUFFICIENT);
            }
            long beforeOnHand = before.getOnHandQty() == null ? 0 : before.getOnHandQty();
            long beforeReserved = before.getReservedQty() == null ? 0 : before.getReservedQty();
            logs.add(StockLog.builder()
                    .tenantId(tenantId)
                    .shopId(shopId)
                    .stockShopId(key.shopId())
                    .operationId(ref.id())
                    .operationNo(ref.operationNo())
                    .skuId(key.skuId())
                    .warehouseId(key.warehouseId())
                    .bizType(OperationType.RESERVE.name())
                    .bizNo(request.getOrderNo())
                    .operationType(OperationType.RESERVE.name())
                    .changeOnHand(0L)
                    .changeReserved(qty)
                    .beforeOnHand(beforeOnHand)
                    .afterOnHand(beforeOnHand)
                    .beforeReserved(beforeReserved)
                    .afterReserved(beforeReserved + qty)
                    .build());
        }

        // 8. 落预占主记录 + 明细（保留行级拆分快照）
        StockReservation reservation = StockReservation.builder()
                .tenantId(tenantId)
                .shopId(shopId)
                .reservationNo("RSV-" + IdWorker.getId())
                .orderNo(request.getOrderNo())
                .status(initialStatus)
                .expireAt(expireAt)
                .reservedAt(now)
                .build();
        reservationRepository.save(reservation);
        List<StockReservationItem> items = allocations.stream()
                .map(a -> StockReservationItem.builder()
                        .tenantId(tenantId)
                        .reservationId(reservation.getId())
                        .orderLineNo(a.orderLineNo())
                        .stockId(a.stockId())
                        .skuId(a.skuId())
                        .warehouseId(a.warehouseId())
                        .shopId(a.stockShopId())
                        .quantity(a.quantity())
                        .build())
                .toList();
        itemRepository.insertAll(items);

        return new OperationOutcome(toInfo(reservation, items), logs);
    }

    /**
     * 构建候选库存：按 SKU 分组，排序交给分配策略。
     */
    private Map<Long, List<AllocationCandidate>> buildCandidates(long tenantId, List<Long> skuIds,
                                                                 List<Long> warehouseIds,
                                                                 Map<Long, ShopWarehouseView> viewByWarehouse) {
        List<InventoryStock> stocks = stockRepository.findByWarehousesAndSkus(tenantId, warehouseIds, skuIds);
        Map<Long, List<AllocationCandidate>> candidatesBySku = new HashMap<>();
        for (InventoryStock stock : stocks) {
            ShopWarehouseView view = viewByWarehouse.get(stock.getWarehouseId());
            if (view == null) {
                continue;
            }
            long ownerShopId = stock.getShopId() == null ? 0L : stock.getShopId();
            candidatesBySku.computeIfAbsent(stock.getSkuId(), k -> new ArrayList<>())
                    .add(new AllocationCandidate(view.bindingId(), stock.getSkuId(),
                            stock.getWarehouseId(), ownerShopId, stock.getId(),
                            stock.available(), view.priority(), view.isDefault()));
        }
        return candidatesBySku;
    }

    /**
     * 批量校验 SKU 租户归属与各库存归属店铺的经营权限（单次 RPC，fail-close）。
     */
    private void assertAllocatedSkuUsable(List<StockAllocation> allocations, long tenantId, long shopId) {
        List<Long> skuIds = allocations.stream().map(StockAllocation::skuId).distinct().toList();
        if (skuIds.size() > ORDER_LINE_LIMIT) {
            throw new StockBusinessException(StockErrorCode.STOCK_SKU_BATCH_TOO_LARGE);
        }
        Map<Long, SkuOwnershipView> views = productCatalogGateway.getOwnershipViews(skuIds);
        for (StockAllocation allocation : allocations) {
            // 防御性归属断言：分配到的库存只能是下单店铺私有或同租户共享，
            // 防止可用仓数据异常时把其他店铺库存分配给本店铺订单
            if (allocation.stockShopId() != shopId && allocation.stockShopId() != 0L) {
                throw new StockBusinessException(StockErrorCode.STOCK_SHOP_STOCK_MISMATCH);
            }
            StockDomainService.assertSkuUsable(views.get(allocation.skuId()),
                    tenantId, allocation.stockShopId());
        }
    }

    /**
     * 按订单号释放预占（超时关闭/未支付取消）：先定位预占编号再走标准释放链路。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReservationInfo releaseByOrder(long tenantId, long shopId, String idempotencyKey, String orderNo) {
        String reservationNo = reservationRepository.findByOrderNo(tenantId, shopId, orderNo)
                .map(StockReservation::getReservationNo)
                .orElseThrow(() -> new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
        return transition(tenantId, shopId, idempotencyKey, reservationNo, OperationType.RELEASE);
    }

    // -------------------- 扣减 / 释放 / 过期 --------------------

    private ReservationInfo transition(long tenantId, long shopId, String idempotencyKey,
                                       String reservationNo, OperationType type) {
        requireShop(shopId);
        // 业务单号取订单号（不存在时回退预占编号，真正的存在性校验在事务内完成）
        String bizNo = reservationRepository.findByReservationNo(tenantId, reservationNo)
                .map(StockReservation::getOrderNo)
                .orElse(reservationNo);
        return operationAppService.execute(tenantId, shopId, idempotencyKey, type,
                reservationNo, bizNo, ReservationInfo.class,
                ref -> doTransition(tenantId, shopId, reservationNo, type, ref));
    }

    private OperationOutcome doTransition(long tenantId, long shopId, String reservationNo,
                                          OperationType type, OperationRef ref) {
        // 锁主记录串行化状态迁移（终态不可再迁移，由实体状态机校验）
        StockReservation reservation = reservationRepository.findByReservationNoForUpdate(tenantId, reservationNo)
                .orElseThrow(() -> new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
        switch (type) {
            case DEDUCT -> reservation.deduct();
            case RELEASE -> reservation.release();
            case EXPIRE -> reservation.expire();
            default -> throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_STATUS_INVALID);
        }

        // 原始分配明细快照：不重查当前绑定与库存归属（不变量 #8）
        List<StockReservationItem> items =
                itemRepository.findByReservationId(tenantId, reservation.getId());
        if (items.isEmpty()) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND);
        }

        TreeMap<StockKey, Long> qtyByKey = new TreeMap<>();
        for (StockReservationItem item : items) {
            qtyByKey.merge(new StockKey(tenantId,
                            item.getShopId() == null ? 0L : item.getShopId(),
                            item.getSkuId(), item.getWarehouseId()),
                    item.getQuantity(), Long::sum);
        }

        boolean isDeduct = type == OperationType.DEDUCT;
        List<StockLog> logs = new ArrayList<>(qtyByKey.size());
        for (Map.Entry<StockKey, Long> entry : qtyByKey.entrySet()) {
            StockKey key = entry.getKey();
            long qty = entry.getValue();
            InventoryStock before = stockRepository.findForUpdate(key)
                    .orElseThrow(() -> new ReservationBusinessException(
                            ReservationErrorCode.RESERVATION_NOT_FOUND));
            int rows = isDeduct
                    ? stockRepository.deductByQty(key, qty)
                    : stockRepository.releaseByQty(key, qty);
            if (rows == 0) {
                throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_CONCURRENT_MODIFIED);
            }
            long beforeOnHand = before.getOnHandQty() == null ? 0 : before.getOnHandQty();
            long beforeReserved = before.getReservedQty() == null ? 0 : before.getReservedQty();
            logs.add(StockLog.builder()
                    .tenantId(tenantId)
                    .shopId(shopId)
                    .stockShopId(key.shopId())
                    .operationId(ref.id())
                    .operationNo(ref.operationNo())
                    .skuId(key.skuId())
                    .warehouseId(key.warehouseId())
                    .bizType(type.name())
                    .bizNo(reservation.getOrderNo())
                    .operationType(type.name())
                    .changeOnHand(isDeduct ? -qty : 0L)
                    .changeReserved(-qty)
                    .beforeOnHand(beforeOnHand)
                    .afterOnHand(isDeduct ? beforeOnHand - qty : beforeOnHand)
                    .beforeReserved(beforeReserved)
                    .afterReserved(beforeReserved - qty)
                    .build());
        }

        // 状态更新与库存变更同一事务（不变量 #11 / #12）
        reservationRepository.update(reservation);
        return new OperationOutcome(toInfo(reservation, items), logs);
    }

    // -------------------- 公共 --------------------

    /**
     * TCC Cancel 执行体：锁主记录（按订单号）→ 状态机校验 → 按冻结明细快照回减。
     * 与既有 release 的差异：状态来源为 FROZEN(0)，且已 RELEASED 时直接幂等返回。
     */
    private OperationOutcome doCancelFrozen(long tenantId, long shopId, String orderNo, OperationRef ref) {
        StockReservation reservation = reservationRepository.findByOrderNoForUpdate(tenantId, shopId, orderNo)
                .orElseThrow(() -> new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
        List<StockReservationItem> items =
                itemRepository.findByReservationId(tenantId, reservation.getId());
        if (items.isEmpty()) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND);
        }
        if (reservation.getStatus() == ReservationStatus.RELEASED) {
            return new OperationOutcome(toInfo(reservation, items), new ArrayList<>());
        }
        reservation.cancelFrozen();

        TreeMap<StockKey, Long> qtyByKey = new TreeMap<>();
        for (StockReservationItem item : items) {
            qtyByKey.merge(new StockKey(tenantId,
                            item.getShopId() == null ? 0L : item.getShopId(),
                            item.getSkuId(), item.getWarehouseId()),
                    item.getQuantity(), Long::sum);
        }
        List<StockLog> logs = new ArrayList<>(qtyByKey.size());
        for (Map.Entry<StockKey, Long> entry : qtyByKey.entrySet()) {
            StockKey key = entry.getKey();
            long qty = entry.getValue();
            InventoryStock before = stockRepository.findForUpdate(key)
                    .orElseThrow(() -> new ReservationBusinessException(
                            ReservationErrorCode.RESERVATION_NOT_FOUND));
            int rows = stockRepository.releaseByQty(key, qty);
            if (rows == 0) {
                throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_CONCURRENT_MODIFIED);
            }
            long beforeOnHand = before.getOnHandQty() == null ? 0 : before.getOnHandQty();
            long beforeReserved = before.getReservedQty() == null ? 0 : before.getReservedQty();
            logs.add(StockLog.builder()
                    .tenantId(tenantId)
                    .shopId(shopId)
                    .stockShopId(key.shopId())
                    .operationId(ref.id())
                    .operationNo(ref.operationNo())
                    .skuId(key.skuId())
                    .warehouseId(key.warehouseId())
                    .bizType(OperationType.RELEASE.name())
                    .bizNo(orderNo)
                    .operationType(OperationType.RELEASE.name())
                    .changeOnHand(0L)
                    .changeReserved(-qty)
                    .beforeOnHand(beforeOnHand)
                    .afterOnHand(beforeOnHand)
                    .beforeReserved(beforeReserved)
                    .afterReserved(beforeReserved - qty)
                    .build());
        }
        reservationRepository.update(reservation);
        return new OperationOutcome(toInfo(reservation, items), logs);
    }

    // -------------------- 公共（基础） --------------------

    private void requireShop(long shopId) {
        if (shopId <= 0) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_SHOP_REQUIRED);
        }
    }

    private TreeMap<StockKey, Long> aggregateByStockKey(long tenantId, List<StockAllocation> allocations) {
        TreeMap<StockKey, Long> qtyByKey = new TreeMap<>();
        for (StockAllocation allocation : allocations) {
            qtyByKey.merge(new StockKey(tenantId, allocation.stockShopId(),
                    allocation.skuId(), allocation.warehouseId()), allocation.quantity(), Long::sum);
        }
        return qtyByKey;
    }

    private ReservationInfo toInfo(StockReservation reservation, List<StockReservationItem> items) {
        return ReservationInfo.builder()
                .id(reservation.getId())
                .tenantId(reservation.getTenantId())
                .shopId(reservation.getShopId())
                .reservationNo(reservation.getReservationNo())
                .orderNo(reservation.getOrderNo())
                .status(reservation.getStatus() == null ? null : reservation.getStatus().code())
                .expireAt(reservation.getExpireAt())
                .reservedAt(reservation.getReservedAt())
                .deductedAt(reservation.getDeductedAt())
                .releasedAt(reservation.getReleasedAt())
                .expiredAt(reservation.getExpiredAt())
                .createdAt(reservation.getCreatedAt())
                .items(items.stream().map(this::toItemInfo).toList())
                .build();
    }

    private ReservationItemInfo toItemInfo(StockReservationItem item) {
        return ReservationItemInfo.builder()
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
