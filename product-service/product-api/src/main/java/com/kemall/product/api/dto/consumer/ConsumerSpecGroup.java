package com.kemall.product.api.dto.consumer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 消费者规格维度分组。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsumerSpecGroup implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long specId;

    private String specName;

    private List<ConsumerSpecValue> values;
}
