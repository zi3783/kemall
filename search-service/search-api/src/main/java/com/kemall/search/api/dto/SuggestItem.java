package com.kemall.search.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 搜索补全项。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SuggestItem implements Serializable {

    private static final long serialVersionUID = 1L;

    private String text;

    private Long spuId;
}
