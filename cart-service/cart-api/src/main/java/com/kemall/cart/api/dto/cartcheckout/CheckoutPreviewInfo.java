package com.kemall.cart.api.dto.cartcheckout;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 结算预览结果。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutPreviewInfo {

    /** 按店铺分组的可结算商品 */
    private List<CheckoutGroupInfo> groups;

    /** 已选中但失效的商品，不参与结算 */
    private List<CheckoutLineInfo> invalidItems;

    /** 可结算分组数 */
    private Integer groupCount;
}
