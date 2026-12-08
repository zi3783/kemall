package com.kemall.inventory.warehouse.domain.model;

import com.kemall.inventory.warehouse.domain.exception.BindingErrorCode;
import com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 店铺仓库绑定实体。
 *
 * <p>{@code shopId} 为获得仓库使用权限的店铺；租户共享仓库可绑给多个店铺，
 * 店铺私有仓库只能绑给其归属店铺。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShopWarehouseBinding {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long warehouseId;

    private boolean defaultBinding;

    private Integer priority;

    private BindingStatus status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public void activate() {
        this.status = BindingStatus.ENABLED;
    }

    /**
     * 解绑：停用并取消默认标记。
     */
    public void deactivate() {
        this.status = BindingStatus.DISABLED;
        this.defaultBinding = false;
    }

    public void markDefault() {
        this.defaultBinding = true;
    }

    public void clearDefault() {
        this.defaultBinding = false;
    }

    public void changePriority(int priority) {
        if (priority < 0) {
            throw new WarehouseBusinessException(BindingErrorCode.BINDING_PRIORITY_INVALID);
        }
        this.priority = priority;
    }
}
