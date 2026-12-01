package com.kemall.product.api.dto.specification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 规格值信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpecificationValueInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long specificationId;

    private String valueCode;

    private String valueName;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
