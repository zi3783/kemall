package com.kemall.inventory.api.dto.stock;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 批量 SKU 库存查询请求。
 */
@Data
public class BatchStockQueryRequest {

    /** SKU ID 集合，最多 100 个 */
    @NotEmpty(message = "SKU ID 集合不能为空")
    private List<Long> skuIds;
}
