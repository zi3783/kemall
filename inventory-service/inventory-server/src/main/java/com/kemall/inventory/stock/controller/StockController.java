package com.kemall.inventory.stock.controller;

import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.inventory.api.dto.stock.AdjustStockRequest;
import com.kemall.inventory.api.dto.stock.BatchStockQueryRequest;
import com.kemall.inventory.api.dto.stock.InitializeStockRequest;
import com.kemall.inventory.api.dto.stock.InboundStockRequest;
import com.kemall.inventory.api.dto.stock.StockDetailInfo;
import com.kemall.inventory.api.dto.stock.StockSummaryInfo;
import com.kemall.inventory.stock.application.service.StockQueryAppService;
import com.kemall.inventory.stock.operation.application.service.StockOperationAppService;
import com.kemall.inventory.warehouse.application.support.AccessScope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 库存接口（需登录；租户共享库存 scope=0，店铺私有库存 scope=当前店铺）。
 */
@RestController
@RequestMapping("/v1/stocks")
@RequiredArgsConstructor
@Tag(name = "库存")
public class StockController {

    private final StockOperationAppService stockOperationAppService;

    private final StockQueryAppService stockQueryAppService;

    @Operation(summary = "库存初始化（幂等）")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:initialize','inventory:shop:stock:initialize')")
    @PostMapping("/initialize")
    public Result<StockDetailInfo> initialize(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                              @Valid @RequestBody InitializeStockRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockOperationAppService.initialize(
                scope.tenantId(), scope.shopId(), idempotencyKey, request));
    }

    @Operation(summary = "库存入库")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:inbound','inventory:shop:stock:inbound')")
    @PostMapping("/inbound")
    public Result<StockDetailInfo> inbound(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                           @Valid @RequestBody InboundStockRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockOperationAppService.inbound(
                scope.tenantId(), scope.shopId(), idempotencyKey, request));
    }

    @Operation(summary = "库存调整（增量）")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:adjust','inventory:shop:stock:adjust')")
    @PostMapping("/adjust")
    public Result<StockDetailInfo> adjust(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                          @Valid @RequestBody AdjustStockRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockOperationAppService.adjust(
                scope.tenantId(), scope.shopId(), idempotencyKey, request));
    }

    @Operation(summary = "单 SKU 跨仓库存明细")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @GetMapping
    public Result<List<StockDetailInfo>> bySku(@RequestParam Long skuId) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockQueryAppService.bySku(scope.tenantId(), scope.shopId(), skuId));
    }

    @Operation(summary = "批量 SKU 库存查询（<=100）")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @PostMapping("/batch-query")
    public Result<Map<Long, StockSummaryInfo>> batchQuery(@Valid @RequestBody BatchStockQueryRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockQueryAppService.batchQuery(scope.tenantId(), scope.shopId(), request));
    }

    @Operation(summary = "按仓库分页查询库存")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @GetMapping("/by-warehouse/{warehouseId}")
    public Result<PageResult<StockDetailInfo>> byWarehouse(@PathVariable long warehouseId,
                                                           @RequestParam(defaultValue = "1") long page,
                                                           @RequestParam(defaultValue = "20") long size) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockQueryAppService.byWarehouse(
                scope.tenantId(), scope.shopId(), warehouseId, PageQuery.of(page, size)));
    }

    @Operation(summary = "按店铺分页查询库存")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @GetMapping("/shop")
    public Result<PageResult<StockDetailInfo>> byShop(@RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "20") long size) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockQueryAppService.byShop(
                scope.tenantId(), scope.shopId(), PageQuery.of(page, size)));
    }
}
