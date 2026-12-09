package com.kemall.inventory.reservation.controller;

import com.kemall.common.contract.result.Result;
import com.kemall.inventory.api.dto.reservation.ReserveStockRequest;
import com.kemall.inventory.api.dto.reservation.ReservationInfo;
import com.kemall.inventory.api.dto.reservation.ReservationItemInfo;
import com.kemall.inventory.reservation.application.service.ReservationCommandAppService;
import com.kemall.inventory.reservation.application.service.ReservationQueryAppService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 库存预占接口（需店铺登录；预占只能由店铺发起，租户级用户无预占操作权限）。
 */
@RestController
@RequestMapping("/v1/reservations")
@RequiredArgsConstructor
@Tag(name = "库存预占")
public class ReservationController {

    private final ReservationCommandAppService reservationCommandAppService;

    private final ReservationQueryAppService reservationQueryAppService;

    @Operation(summary = "创建预占（all-or-nothing）")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:reserve','inventory:shop:reservation:reserve')")
    @PostMapping("/reserve")
    public Result<ReservationInfo> reserve(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                           @Valid @RequestBody ReserveStockRequest request) {
        AccessScope scope = AccessScope.current();
        return Result.success(reservationCommandAppService.reserve(
                scope.tenantId(), scope.shopId(), idempotencyKey, request));
    }

    @Operation(summary = "预占扣减")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:deduct','inventory:shop:reservation:deduct')")
    @PostMapping("/{reservationNo}/deduct")
    public Result<ReservationInfo> deduct(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                          @PathVariable String reservationNo) {
        AccessScope scope = AccessScope.current();
        return Result.success(reservationCommandAppService.deduct(
                scope.tenantId(), scope.shopId(), idempotencyKey, reservationNo));
    }

    @Operation(summary = "预占释放")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:release','inventory:shop:reservation:release')")
    @PostMapping("/{reservationNo}/release")
    public Result<ReservationInfo> release(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                           @PathVariable String reservationNo) {
        AccessScope scope = AccessScope.current();
        return Result.success(reservationCommandAppService.release(
                scope.tenantId(), scope.shopId(), idempotencyKey, reservationNo));
    }

    @Operation(summary = "预占过期释放")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:expire','inventory:shop:reservation:expire')")
    @PostMapping("/{reservationNo}/expire")
    public Result<ReservationInfo> expire(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                          @PathVariable String reservationNo) {
        AccessScope scope = AccessScope.current();
        return Result.success(reservationCommandAppService.expire(
                scope.tenantId(), scope.shopId(), idempotencyKey, reservationNo));
    }

    @Operation(summary = "按订单号查询预占")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:list','inventory:shop:reservation:list')")
    @GetMapping("/by-order/{orderNo}")
    public Result<ReservationInfo> byOrderNo(@PathVariable String orderNo) {
        AccessScope scope = AccessScope.current();
        return Result.success(reservationQueryAppService.byOrderNo(
                scope.tenantId(), scope.shopId(), orderNo));
    }

    @Operation(summary = "按预占编号查询预占")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:list','inventory:shop:reservation:list')")
    @GetMapping("/{reservationNo}")
    public Result<ReservationInfo> byReservationNo(@PathVariable String reservationNo) {
        AccessScope scope = AccessScope.current();
        return Result.success(reservationQueryAppService.byReservationNo(
                scope.tenantId(), reservationNo));
    }

    @Operation(summary = "查询预占分配明细")
    @PreAuthorize("hasAnyAuthority('inventory:tenant:reservation:list','inventory:shop:reservation:list')")
    @GetMapping("/{reservationNo}/items")
    public Result<List<ReservationItemInfo>> items(@PathVariable String reservationNo) {
        AccessScope scope = AccessScope.current();
        return Result.success(reservationQueryAppService.items(scope.tenantId(), reservationNo));
    }

    @Operation(summary = "过期预占积压数量（监控）")
    @PreAuthorize("hasAuthority('inventory:tenant:reservation:list')")
    @GetMapping("/expired-stats")
    public Result<Long> expiredStats() {
        return Result.success(reservationQueryAppService.countExpired());
    }
}
