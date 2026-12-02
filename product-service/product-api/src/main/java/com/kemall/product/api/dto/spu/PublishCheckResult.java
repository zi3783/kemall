package com.kemall.product.api.dto.spu;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 发布校验结果（聚合全部校验项，不 fail-fast）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PublishCheckResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long spuId;

    /** 全部校验项通过才为 true */
    private boolean passed;

    private List<PublishCheckItem> items;
}
