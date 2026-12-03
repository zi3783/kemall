package com.kemall.product.api.dto.consumer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 消费者规格值。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsumerSpecValue implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long valueId;

    private String valueName;
}
