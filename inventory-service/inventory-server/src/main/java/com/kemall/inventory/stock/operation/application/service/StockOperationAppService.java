package com.kemall.inventory.stock.operation.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.result.PageResult;
import com.kemall.inventory.api.dto.stock.AdjustStockRequest;
import com.kemall.inventory.api.dto.stock.InitializeStockRequest;
import com.kemall.inventory.api.dto.stock.InboundStockRequest;
import com.kemall.inventory.api.dto.stock.StockDetailInfo;
import com.kemall.inventory.stock.application.service.StockCommandAppService;
import com.kemall.inventory.stock.application.service.StockMutationResult;
import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;
import com.kemall.inventory.stock.log.domain.model.StockLog;
import com.kemall.inventory.stock.log.domain.repository.StockLogRepository;
import com.kemall.inventory.stock.operation.domain.exception.OperationBusinessException;
import com.kemall.inventory.stock.operation.domain.exception.OperationErrorCode;
import com.kemall.inventory.stock.operation.domain.model.OperationType;
import com.kemall.inventory.stock.operation.domain.model.StockOperation;
import com.kemall.inventory.stock.operation.domain.repository.OperationRepository;
import com.kemall.inventory.stock.operation.domain.service.OperationDomainService;
import com.kemall.inventory.warehouse.domain.model.Warehouse;
import com.kemall.inventory.warehouse.domain.model.WarehouseQuery;
import com.kemall.inventory.warehouse.domain.model.WarehouseStatus;
import com.kemall.inventory.warehouse.domain.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 库存操作编排服务：幂等键串行化 + 重放 / 冲突判定 + 委托业务变更 + 流水追加 + 操作落库。
 *
 * <p>同幂等键的请求通过 MySQL 命名锁跨实例串行化；锁、业务变更、流水、操作记录在
 * 同一事务内提交，任一失败全部回滚。结果快照以 JSON 持久化于 {@code stock_operation.result_json}，
 * 重放时直接反序列化返回，不再执行业务变更。</p>
 *
 * <p>模板对流水数量无假设：单条（初始化 / 入库 / 调整）或多条（预占一次变更多个库存行）均可。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockOperationAppService {

    /** 同幂等键锁等待超时（秒） */
    private static final int IDEMPOTENCY_LOCK_TIMEOUT_SECONDS = 5;

    /** 退货入库仓库定位扫描上限（店铺自有仓数量级极小） */
    private static final int WAREHOUSE_LOCATE_LIMIT = 100;

    private final OperationRepository operationRepository;

    private final StockCommandAppService stockCommandAppService;

    private final StockLogRepository stockLogRepository;

    private final WarehouseRepository warehouseRepository;

    private final ObjectMapper objectMapper;

    /**
     * 操作引用：操作 ID 与操作编号在模板内生成，供业务侧关联流水与明细。
     */
    public record OperationRef(long id, String operationNo) {
    }

    /**
     * 业务处理结果：可重放快照 + 本次产生的流水列表。
     */
    public record OperationOutcome(Object snapshot, List<StockLog> logs) {
    }

    /**
     * 业务处理器：执行业务变更并产出结果与流水。
     */
    @FunctionalInterface
    public interface OperationHandler {
        OperationOutcome invoke(OperationRef ref);
    }

    /**
     * 库存初始化（幂等）。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockDetailInfo initialize(long tenantId, long shopId, String idempotencyKey,
                                      InitializeStockRequest request) {
        return execute(tenantId, shopId, idempotencyKey, OperationType.INITIALIZE, request,
                idempotencyKey, StockDetailInfo.class,
                ref -> {
                    StockMutationResult result = stockCommandAppService.initialize(tenantId, shopId, request);
                    return new OperationOutcome(result.after(), List.of(
                            buildStockLog(tenantId, shopId, ref, OperationType.INITIALIZE,
                                    idempotencyKey, request, result)));
                });
    }

    /**
     * 库存入库（幂等）。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockDetailInfo inbound(long tenantId, long shopId, String idempotencyKey,
                                   InboundStockRequest request) {
        return execute(tenantId, shopId, idempotencyKey, OperationType.INBOUND, request,
                idempotencyKey, StockDetailInfo.class,
                ref -> {
                    StockMutationResult result = stockCommandAppService.inbound(tenantId, shopId, request);
                    return new OperationOutcome(result.after(), List.of(
                            buildStockLog(tenantId, shopId, ref, OperationType.INBOUND,
                                    idempotencyKey, request, result)));
                });
    }

    /**
     * 库存调整（幂等）。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockDetailInfo adjust(long tenantId, long shopId, String idempotencyKey,
                                  AdjustStockRequest request) {
        return execute(tenantId, shopId, idempotencyKey, OperationType.ADJUST, request,
                idempotencyKey, StockDetailInfo.class,
                ref -> {
                    StockMutationResult result = stockCommandAppService.adjust(tenantId, shopId, request);
                    return new OperationOutcome(result.after(), List.of(
                            buildStockLog(tenantId, shopId, ref, OperationType.ADJUST,
                                    idempotencyKey, request, result)));
                });
    }

    /**
     * 售后退货入库结果快照（持久化于 result_json，重放时还原库存操作单号）。
     */
    public record AftersaleInboundSnapshot(String operationNo, Long warehouseId, Long stockOwnerShopId,
                                           Long skuId, Long quantity, Long onHandQtyAfter) {
    }

    /**
     * 售后退货入库（幂等）：店铺自有启用仓按 warehouseId 升序定位，实物在库原子累加。
     *
     * <p>仓库由 Provider 定位（调用方不感知仓库）；库存行不存在时自动初始化为 0 后累加。
     * 幂等模板内同键同参重放返回首次结果快照（含库存操作单号），异参拒绝。
     * biz_no 记录售后单号，便于跨服务对账追溯。</p>
     *
     * @param idempotencyKey 幂等键（建议 = AFTERSALE-INBOUND:{aftersaleNo}:{aftersaleItemId}）
     * @param aftersaleNo    售后单号（落 stock_operation.biz_no / stock_log.biz_no）
     */
    @Transactional(rollbackFor = Exception.class)
    public AftersaleInboundSnapshot aftersaleInbound(long tenantId, long shopId, String idempotencyKey,
                                                     String aftersaleNo, long skuId, long quantity) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID,
                    Map.of("rule", "idempotencyKey required"));
        }
        if (aftersaleNo == null || aftersaleNo.isBlank()) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID,
                    Map.of("rule", "aftersaleNo required"));
        }
        if (quantity <= 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_QTY_INVALID);
        }
        Warehouse warehouse = locateReturnWarehouse(tenantId, shopId);
        long stockOwnerShopId = warehouse.getShopId() == null ? 0L : warehouse.getShopId();

        InboundStockRequest request = new InboundStockRequest();
        request.setSkuId(skuId);
        request.setWarehouseId(warehouse.getId());
        request.setQuantity(quantity);

        return execute(tenantId, shopId, idempotencyKey, OperationType.INBOUND, request, aftersaleNo,
                AftersaleInboundSnapshot.class,
                ref -> {
                    StockMutationResult result = stockCommandAppService.inbound(tenantId, shopId, request);
                    return new OperationOutcome(new AftersaleInboundSnapshot(
                                    ref.operationNo(), warehouse.getId(), stockOwnerShopId,
                                    skuId, quantity, result.after().getOnHandQty()),
                            List.of(buildStockLog(tenantId, shopId, ref, OperationType.INBOUND,
                                    aftersaleNo, request, result)));
                });
    }

    /**
     * 定位退货入库仓库：店铺自有启用仓按 warehouseId 升序取第一个。
     */
    private Warehouse locateReturnWarehouse(long tenantId, long shopId) {
        if (shopId <= 0) {
            throw new StockBusinessException(StockErrorCode.STOCK_SHOP_UNAVAILABLE);
        }
        WarehouseQuery query = new WarehouseQuery(tenantId, shopId, null, WarehouseStatus.ENABLED, null);
        PageResult<Warehouse> page = warehouseRepository.findPage(query, 1, WAREHOUSE_LOCATE_LIMIT);
        return page.getRecords().stream()
                .min(Comparator.comparing(Warehouse::getId))
                .orElseThrow(() -> new StockBusinessException(StockErrorCode.STOCK_WAREHOUSE_MISMATCH,
                        Map.of("shopId", String.valueOf(shopId))));
    }

    /**
     * 幂等执行模板（公开，供其他子域复用）：
     * 规范化 + 哈希 → 串行锁 → 重放 / 冲突 → 业务处理 → 批量记流水 → 落操作记录。
     *
     * @param bizNo 业务单号（落 stock_operation.biz_no / stock_log.biz_no，用于追溯）
     * @param snapshotType 重放时反序列化的快照类型
     */
    @Transactional(rollbackFor = Exception.class)
    public <T> T execute(long tenantId, long shopId, String idempotencyKey,
                         OperationType type, Object request, String bizNo,
                         Class<T> snapshotType, OperationHandler handler) {
        String requestHash = OperationDomainService.hashRequest(
                OperationDomainService.normalizeRequest(request));

        operationRepository.acquireIdempotencyLock(tenantId, shopId, idempotencyKey,
                IDEMPOTENCY_LOCK_TIMEOUT_SECONDS);
        try {
            Optional<StockOperation> existing =
                    operationRepository.findByIdempotencyKey(tenantId, shopId, idempotencyKey);
            if (existing.isPresent()) {
                StockOperation op = existing.get();
                if (OperationDomainService.isReplay(op, requestHash)) {
                    return replay(op, snapshotType);
                }
                OperationDomainService.assertNoConflict(op, requestHash);
            }

            OperationRef ref = newOperationRef(type);
            OperationOutcome outcome = handler.invoke(ref);

            stockLogRepository.appendAll(outcome.logs());
            operationRepository.save(buildOperation(ref, tenantId, shopId, idempotencyKey,
                    type, bizNo, requestHash, outcome.snapshot()));

            return snapshotType.cast(outcome.snapshot());
        } finally {
            operationRepository.releaseIdempotencyLock(tenantId, shopId, idempotencyKey);
        }
    }

    private OperationRef newOperationRef(OperationType type) {
        long operationId = IdWorker.getId();
        return new OperationRef(operationId, "INV-" + type.name() + "-" + operationId);
    }

    /**
     * 重放：反序列化 result_json 返回历史成功结果。
     */
    private <T> T replay(StockOperation operation, Class<T> snapshotType) {
        if (operation.getResultJson() == null || operation.getResultJson().isBlank()) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
        try {
            return objectMapper.readValue(operation.getResultJson(), snapshotType);
        } catch (JsonProcessingException e) {
            log.error("[INVENTORY][OP] 重放结果反序列化失败，operationNo={}", operation.getOperationNo(), e);
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
    }

    private StockOperation buildOperation(OperationRef ref, long tenantId, long shopId,
                                          String idempotencyKey, OperationType type,
                                          String bizNo, String requestHash, Object snapshot) {
        return StockOperation.builder()
                .id(ref.id())
                .tenantId(tenantId)
                .shopId(shopId)
                .operationNo(ref.operationNo())
                .idempotencyKey(idempotencyKey)
                .operationType(type)
                .bizType(type.name())
                .bizNo(bizNo)
                .requestHash(requestHash)
                .status(StockOperation.STATUS_SUCCESS)
                .resultJson(serializeResult(snapshot))
                .completedAt(LocalDateTime.now())
                .build();
    }

    private StockLog buildStockLog(long tenantId, long operatingShopId, OperationRef ref,
                                   OperationType type, String bizNo,
                                   Object request, StockMutationResult result) {
        long skuId = resolveSkuId(request);
        long warehouseId = resolveWarehouseId(request);
        long changeOnHand = result.after().getOnHandQty() - result.beforeOnHand();
        long changeReserved = result.after().getReservedQty() - result.beforeReserved();
        return StockLog.builder()
                .tenantId(tenantId)
                .shopId(operatingShopId)
                .stockShopId(result.stockShopId())
                .operationId(ref.id())
                .operationNo(ref.operationNo())
                .skuId(skuId)
                .warehouseId(warehouseId)
                .bizType(type.name())
                .bizNo(bizNo)
                .operationType(type.name())
                .changeOnHand(changeOnHand)
                .changeReserved(changeReserved)
                .beforeOnHand(result.beforeOnHand())
                .afterOnHand(result.after().getOnHandQty())
                .beforeReserved(result.beforeReserved())
                .afterReserved(result.after().getReservedQty())
                .build();
    }

    private long resolveSkuId(Object request) {
        if (request instanceof InitializeStockRequest r) {
            return r.getSkuId();
        }
        if (request instanceof InboundStockRequest r) {
            return r.getSkuId();
        }
        if (request instanceof AdjustStockRequest r) {
            return r.getSkuId();
        }
        throw new OperationBusinessException(OperationErrorCode.OPERATION_TYPE_INVALID);
    }

    private long resolveWarehouseId(Object request) {
        if (request instanceof InitializeStockRequest r) {
            return r.getWarehouseId();
        }
        if (request instanceof InboundStockRequest r) {
            return r.getWarehouseId();
        }
        if (request instanceof AdjustStockRequest r) {
            return r.getWarehouseId();
        }
        throw new OperationBusinessException(OperationErrorCode.OPERATION_TYPE_INVALID);
    }

    private String serializeResult(Object snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
    }
}
