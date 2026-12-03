package com.kemall.product.api.dto.consumer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 消费者分类树节点（仅平台分类）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsumerCategoryTreeInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long parentId;

    private String categoryCode;

    private String categoryName;

    private Integer level;

    private String icon;

    private Integer sortNo;

    private List<ConsumerCategoryTreeInfo> children;
}
