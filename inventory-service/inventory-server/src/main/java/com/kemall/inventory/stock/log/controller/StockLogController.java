package com.kemall.inventory.stock.log.controller;

import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.inventory.api.dto.stock.StockLogInfo;
import com.kemall.inventory.stock.log.application.service.StockLogAppService;
import com.kemall.inventory.warehouse.application.support.AccessScope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 库存流水查询接口。
 */
@RestController
@RequestMapping("/v1/stock-logs")
@RequiredArgsConstructor
@Tag(name = "库存流水")
public class StockLogController {

    private final StockLogAppService stockLogAppService;

    @Operation(summary = "按 SKU 分页查询流水")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @GetMapping("/by-sku")
    public Result<PageResult<StockLogInfo>> bySku(@RequestParam Long skuId,
                                                  @RequestParam(defaultValue = "0") Long stockShopId,
                                                  @RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "20") long size) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockLogAppService.bySku(
                scope.tenantId(), stockShopId == null ? 0L : stockShopId, skuId, PageQuery.of(page, size)));
    }

    @Operation(summary = "按仓库分页查询流水")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @GetMapping("/by-warehouse/{warehouseId}")
    public Result<PageResult<StockLogInfo>> byWarehouse(@PathVariable long warehouseId,
                                                        @RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "20") long size) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockLogAppService.byWarehouse(
                scope.tenantId(), warehouseId, PageQuery.of(page, size)));
    }

    @Operation(summary = "按业务单号查询流水")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @GetMapping("/by-biz")
    public Result<List<StockLogInfo>> byBizNo(@RequestParam String bizType,
                                              @RequestParam String bizNo) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockLogAppService.byBizNo(
                scope.tenantId(), scope.shopId(), bizType, bizNo));
    }

    @Operation(summary = "按操作编号查询流水")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @GetMapping("/by-operation-no/{operationNo}")
    public Result<List<StockLogInfo>> byOperationNo(@PathVariable String operationNo) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockLogAppService.byOperationNo(scope.tenantId(), operationNo));
    }

    @Operation(summary = "按操作类型分页查询流水")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @GetMapping("/by-type")
    public Result<PageResult<StockLogInfo>> byOperationType(@RequestParam String operationType,
                                                            @RequestParam(defaultValue = "1") long page,
                                                            @RequestParam(defaultValue = "20") long size) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockLogAppService.byOperationType(
                scope.tenantId(), operationType, PageQuery.of(page, size)));
    }

    @Operation(summary = "按操作结果分页查询流水")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:stock:list','inventory:shop:stock:list')")
    @GetMapping("/by-result")
    public Result<PageResult<StockLogInfo>> byOperationResult(@RequestParam(defaultValue = "2") int status,
                                                              @RequestParam(defaultValue = "1") long page,
                                                              @RequestParam(defaultValue = "20") long size) {
        AccessScope scope = AccessScope.current();
        return Result.success(stockLogAppService.byOperationResult(
                scope.tenantId(), status, PageQuery.of(page, size)));
    }
}
