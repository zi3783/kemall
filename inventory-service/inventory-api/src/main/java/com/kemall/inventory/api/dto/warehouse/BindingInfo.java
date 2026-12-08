package com.kemall.inventory.api.dto.warehouse;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 店铺仓库绑定信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BindingInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long bindingId;

    private Long tenantId;

    private Long shopId;

    private Long warehouseId;

    private Boolean isDefault;

    private Integer priority;

    /** 1启用 2停用 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
