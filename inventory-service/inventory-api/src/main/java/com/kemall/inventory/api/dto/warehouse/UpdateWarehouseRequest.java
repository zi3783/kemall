package com.kemall.inventory.api.dto.warehouse;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 编辑仓库请求。
 *
 * <p>所有字段均可空：为 null 表示不修改。仓库编码创建后不可变更。</p>
 */
@Data
public class UpdateWarehouseRequest {

    @Size(max = 128, message = "仓库名称长度不能超过 128")
    private String warehouseName;

    /** 1普通仓 2中心仓 3前置仓 4退货仓 */
    private Integer warehouseType;

    /** 地址 JSON 文本，传空字符串表示清空 */
    private String addressJson;

    @Size(max = 64, message = "联系人长度不能超过 64")
    private String contactName;

    @Size(max = 32, message = "联系电话长度不能超过 32")
    private String contactPhone;
}
