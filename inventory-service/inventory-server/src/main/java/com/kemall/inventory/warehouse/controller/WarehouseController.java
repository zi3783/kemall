package com.kemall.inventory.warehouse.controller;

import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.common.contract.result.Result;
import com.kemall.inventory.api.dto.warehouse.ChangeWarehouseStatusRequest;
import com.kemall.inventory.api.dto.warehouse.CreateWarehouseRequest;
import com.kemall.inventory.api.dto.warehouse.UpdateWarehouseRequest;
import com.kemall.inventory.api.dto.warehouse.WarehouseInfo;
import com.kemall.inventory.warehouse.application.service.WarehouseAppService;
import com.kemall.inventory.warehouse.application.support.AccessScope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 仓库接口（需登录，租户 / 店铺作用域取自登录上下文）。
 */
@RestController
@RequestMapping("/v1/warehouses")
@RequiredArgsConstructor
@Tag(name = "仓库")
public class WarehouseController {

    private final WarehouseAppService warehouseAppService;

    @Operation(summary = "创建仓库")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:warehouse:create','inventory:shop:warehouse:create')")
    @PostMapping
    public Result<WarehouseInfo> create(@Valid @RequestBody CreateWarehouseRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(warehouseAppService.create(scope.tenantId(), scope.shopId(), request));
    }

    @Operation(summary = "编辑仓库")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:warehouse:update','inventory:shop:warehouse:update')")
    @PatchMapping("/{warehouseId}")
    public Result<WarehouseInfo> update(@PathVariable long warehouseId,
                                        @Valid @RequestBody UpdateWarehouseRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(
                warehouseAppService.update(scope.tenantId(), scope.shopId(), warehouseId, request));
    }

    @Operation(summary = "启用 / 停用仓库")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:warehouse:status','inventory:shop:warehouse:status')")
    @PatchMapping("/{warehouseId}/status")
    public Result<WarehouseInfo> changeStatus(@PathVariable long warehouseId,
                                              @Valid @RequestBody ChangeWarehouseStatusRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(
                warehouseAppService.changeStatus(scope.tenantId(), scope.shopId(), warehouseId, request));
    }

    @Operation(summary = "仓库详情")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:warehouse:read','inventory:shop:warehouse:read')")
    @GetMapping("/{warehouseId}")
    public Result<WarehouseInfo> detail(@PathVariable long warehouseId) {
        AccessScope scope = AccessScope.current();
        return Result.success(
                warehouseAppService.detail(scope.tenantId(), scope.shopId(), warehouseId));
    }

    @Operation(summary = "仓库分页列表")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:warehouse:list','inventory:shop:warehouse:list')")
    @GetMapping
    public Result<PageResult<WarehouseInfo>> page(
            @RequestParam(required = false) Integer warehouseType,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size) {
        AccessScope scope = AccessScope.current();
        return Result.success(warehouseAppService.page(
                scope.tenantId(), scope.shopId(), warehouseType, status, keyword, PageQuery.of(page, size)));
    }
}
