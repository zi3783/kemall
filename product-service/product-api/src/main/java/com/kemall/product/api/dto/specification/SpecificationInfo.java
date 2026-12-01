package com.kemall.product.api.dto.specification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 规格维度信息（含规格值）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpecificationInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long spuId;

    private String specCode;

    private String specName;

    private Integer sortNo;

    private LocalDateTime createdAt;

    private List<SpecificationValueInfo> values;
}
