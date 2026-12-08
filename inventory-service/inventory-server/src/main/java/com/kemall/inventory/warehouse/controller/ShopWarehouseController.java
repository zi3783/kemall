package com.kemall.inventory.warehouse.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.inventory.api.dto.warehouse.BindWarehouseRequest;
import com.kemall.inventory.api.dto.warehouse.BindingInfo;
import com.kemall.inventory.api.dto.warehouse.ShopWarehouseInfo;
import com.kemall.inventory.api.dto.warehouse.UpdateBindingPriorityRequest;
import com.kemall.inventory.warehouse.application.service.ShopWarehouseBindingAppService;
import com.kemall.inventory.warehouse.application.support.AccessScope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 店铺仓库绑定接口（需登录且处于店铺工作区）。
 */
@RestController
@RequestMapping("/v1/shop-warehouses")
@RequiredArgsConstructor
@Tag(name = "店铺仓库授权")
public class ShopWarehouseController {

    private final ShopWarehouseBindingAppService bindingAppService;

    @Operation(summary = "店铺绑定仓库")
    @PreAuthorize("hasAuthority('inventory:shop:binding:bind')")
    @PostMapping("/bindings")
    public Result<BindingInfo> bind(@Valid @RequestBody BindWarehouseRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(bindingAppService.bind(scope.tenantId(), scope.shopId(), request));
    }

    @Operation(summary = "店铺解绑仓库")
    @PreAuthorize("hasAuthority('inventory:shop:binding:unbind')")
    @DeleteMapping("/bindings/{bindingId}")
    public Result<Void> unbind(@PathVariable long bindingId) {
        AccessScope scope = AccessScope.current();
        bindingAppService.unbind(scope.tenantId(), scope.shopId(), bindingId);
        return Result.success();
    }

    @Operation(summary = "设置默认仓库")
    @PreAuthorize("hasAuthority('inventory:shop:binding:default')")
    @PatchMapping("/bindings/{bindingId}/default")
    public Result<BindingInfo> setDefault(@PathVariable long bindingId) {
        AccessScope scope = AccessScope.current();
        return Result.success(bindingAppService.setDefault(scope.tenantId(), scope.shopId(), bindingId));
    }

    @Operation(summary = "调整仓库优先级")
    @PreAuthorize("hasAuthority('inventory:shop:binding:priority')")
    @PatchMapping("/bindings/{bindingId}/priority")
    public Result<BindingInfo> changePriority(@PathVariable long bindingId,
                                              @Valid @RequestBody UpdateBindingPriorityRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(
                bindingAppService.changePriority(scope.tenantId(), scope.shopId(), bindingId, request));
    }

    @Operation(summary = "查询店铺可用仓库")
    @PreAuthorize("hasAuthority('inventory:shop:binding:list')")
    @GetMapping("/available")
    public Result<List<ShopWarehouseInfo>> available() {
        AccessScope scope = AccessScope.current();
        return Result.success(bindingAppService.available(scope.tenantId(), scope.shopId()));
    }

    @Operation(summary = "查询店铺默认仓库")
    @PreAuthorize("hasAuthority('inventory:shop:binding:list')")
    @GetMapping("/default")
    public Result<ShopWarehouseInfo> defaultWarehouse() {
        AccessScope scope = AccessScope.current();
        return Result.success(bindingAppService.defaultWarehouse(scope.tenantId(), scope.shopId()));
    }
}
