package com.kemall.product.api.dto.specification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 规格组合（笛卡尔积的一项）。
 *
 * <p>specJson 的键为规格编码、值为规格值编码，按规格编码字典序规范化；
 * specHash 为规范化 JSON 的 SHA-256 十六进制摘要。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpecCombination implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<SpecCombinationValue> values;

    private Map<String, String> specJson;

    private String specHash;
}
