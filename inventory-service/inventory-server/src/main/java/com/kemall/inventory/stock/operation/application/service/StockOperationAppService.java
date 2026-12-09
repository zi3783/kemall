package com.kemall.inventory.stock.operation.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.inventory.api.dto.stock.AdjustStockRequest;
import com.kemall.inventory.api.dto.stock.InitializeStockRequest;
import com.kemall.inventory.api.dto.stock.InboundStockRequest;
import com.kemall.inventory.api.dto.stock.StockDetailInfo;
import com.kemall.inventory.stock.application.service.StockCommandAppService;
import com.kemall.inventory.stock.application.service.StockMutationResult;
import com.kemall.inventory.stock.log.domain.model.StockLog;
import com.kemall.inventory.stock.log.domain.repository.StockLogRepository;
import com.kemall.inventory.stock.operation.domain.exception.OperationBusinessException;
import com.kemall.inventory.stock.operation.domain.exception.OperationErrorCode;
import com.kemall.inventory.stock.operation.domain.model.OperationType;
import com.kemall.inventory.stock.operation.domain.model.StockOperation;
import com.kemall.inventory.stock.operation.domain.repository.OperationRepository;
import com.kemall.inventory.stock.operation.domain.service.OperationDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 库存操作编排服务：幂等键串行化 + 重放 / 冲突判定 + 委托库存变更 + 流水追加 + 操作落库。
 *
 * <p>同幂等键的请求通过 MySQL 命名锁跨实例串行化；锁、库存变更、流水、操作记录在
 * 同一事务内提交，任一失败全部回滚。结果快照以 JSON 持久化于 {@code stock_operation.result_json}，
 * 重放时直接反序列化返回，不再执行库存变更。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockOperationAppService {

    /** 同幂等键锁等待超时（秒） */
    private static final int IDEMPOTENCY_LOCK_TIMEOUT_SECONDS = 5;

    private final OperationRepository operationRepository;

    private final StockCommandAppService stockCommandAppService;

    private final StockLogRepository stockLogRepository;

    private final ObjectMapper objectMapper;

    /**
     * 库存初始化（幂等）。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockDetailInfo initialize(long tenantId, long shopId, String idempotencyKey,
                                      InitializeStockRequest request) {
        return execute(tenantId, shopId, idempotencyKey, OperationType.INITIALIZE, request,
                () -> stockCommandAppService.initialize(tenantId, shopId, request));
    }

    /**
     * 库存入库（幂等）。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockDetailInfo inbound(long tenantId, long shopId, String idempotencyKey,
                                   InboundStockRequest request) {
        return execute(tenantId, shopId, idempotencyKey, OperationType.INBOUND, request,
                () -> stockCommandAppService.inbound(tenantId, shopId, request));
    }

    /**
     * 库存调整（幂等）。
     */
    @Transactional(rollbackFor = Exception.class)
    public StockDetailInfo adjust(long tenantId, long shopId, String idempotencyKey,
                                  AdjustStockRequest request) {
        return execute(tenantId, shopId, idempotencyKey, OperationType.ADJUST, request,
                () -> stockCommandAppService.adjust(tenantId, shopId, request));
    }

    /**
     * 幂等执行模板：规范化 + 哈希 → 串行锁 → 重放 / 冲突 → 执行变更 → 记流水 → 落操作记录。
     */
    private StockDetailInfo execute(long tenantId, long shopId, String idempotencyKey,
                                    OperationType type, Object request,
                                    MutationInvoker invoker) {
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
                    return replay(op);
                }
                OperationDomainService.assertNoConflict(op, requestHash);
            }

            StockMutationResult result = invoker.invoke();

            StockOperation operation = buildOperation(tenantId, shopId, idempotencyKey, type,
                    requestHash, result.after());
            StockLog stockLog = buildStockLog(tenantId, shopId, operation, type, request, result);
            stockLogRepository.append(stockLog);
            operationRepository.save(operation);

            return result.after();
        } finally {
            operationRepository.releaseIdempotencyLock(tenantId, shopId, idempotencyKey);
        }
    }

    /**
     * 重放：反序列化 result_json 返回历史成功结果。
     */
    private StockDetailInfo replay(StockOperation operation) {
        if (operation.getResultJson() == null || operation.getResultJson().isBlank()) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
        try {
            return objectMapper.readValue(operation.getResultJson(), StockDetailInfo.class);
        } catch (JsonProcessingException e) {
            log.error("[INVENTORY][OP] 重放结果反序列化失败，operationNo={}", operation.getOperationNo(), e);
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
    }

    private StockOperation buildOperation(long tenantId, long shopId, String idempotencyKey,
                                          OperationType type, String requestHash,
                                          StockDetailInfo after) {
        long operationId = IdWorker.getId();
        String operationNo = "INV-" + type.name() + "-" + operationId;
        return StockOperation.builder()
                .id(operationId)
                .tenantId(tenantId)
                .shopId(shopId)
                .operationNo(operationNo)
                .idempotencyKey(idempotencyKey)
                .operationType(type)
                .bizType(type.name())
                .bizNo(idempotencyKey)
                .requestHash(requestHash)
                .status(StockOperation.STATUS_SUCCESS)
                .resultJson(serializeResult(after))
                .completedAt(LocalDateTime.now())
                .build();
    }

    private StockLog buildStockLog(long tenantId, long operatingShopId, StockOperation operation,
                                   OperationType type, Object request, StockMutationResult result) {
        long skuId = resolveSkuId(request);
        long warehouseId = resolveWarehouseId(request);
        long changeOnHand = result.after().getOnHandQty() - result.beforeOnHand();
        long changeReserved = result.after().getReservedQty() - result.beforeReserved();
        return StockLog.builder()
                .tenantId(tenantId)
                .shopId(operatingShopId)
                .stockShopId(result.stockShopId())
                .operationId(operation.getId())
                .operationNo(operation.getOperationNo())
                .skuId(skuId)
                .warehouseId(warehouseId)
                .bizType(operation.getBizType())
                .bizNo(operation.getBizNo())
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

    private String serializeResult(StockDetailInfo after) {
        try {
            return objectMapper.writeValueAsString(after);
        } catch (JsonProcessingException e) {
            throw new OperationBusinessException(OperationErrorCode.OPERATION_HASH_INVALID);
        }
    }

    @FunctionalInterface
    private interface MutationInvoker {
        StockMutationResult invoke();
    }
}
