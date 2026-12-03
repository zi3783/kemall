package com.kemall.product.api.dto.consumer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 消费者商品属性值。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsumerAttributeInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long attributeId;

    private String attributeName;

    /** 反序列化后的属性值（字符串/数字/布尔/数组） */
    private Object value;
}
