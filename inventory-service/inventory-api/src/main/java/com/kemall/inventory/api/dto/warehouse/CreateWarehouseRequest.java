package com.kemall.inventory.api.dto.warehouse;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建仓库请求。
 *
 * <p>仓库归属由登录上下文决定：租户工作区创建租户共享仓（shop_id=0），
 * 店铺工作区创建店铺私有仓（shop_id=当前店铺）。</p>
 */
@Data
public class CreateWarehouseRequest {

    @NotBlank(message = "仓库编码不能为空")
    @Size(max = 64, message = "仓库编码长度不能超过 64")
    private String warehouseCode;

    @NotBlank(message = "仓库名称不能为空")
    @Size(max = 128, message = "仓库名称长度不能超过 128")
    private String warehouseName;

    /** 1普通仓 2中心仓 3前置仓 4退货仓 */
    @NotNull(message = "仓库类型不能为空")
    private Integer warehouseType;

    /** 地址 JSON 文本，可为空 */
    private String addressJson;

    @Size(max = 64, message = "联系人长度不能超过 64")
    private String contactName;

    @Size(max = 32, message = "联系电话长度不能超过 32")
    private String contactPhone;
}
