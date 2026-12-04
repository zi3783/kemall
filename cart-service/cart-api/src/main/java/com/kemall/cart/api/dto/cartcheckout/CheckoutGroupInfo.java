package com.kemall.cart.api.dto.cartcheckout;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 单个店铺的结算分组。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutGroupInfo {

    private Long cartId;

    private String cartNo;

    private Long tenantId;

    private Long shopId;

    private String currency;

    /** 可结算商品种类数 */
    private Integer itemCount;

    /** 可结算商品总数量 */
    private Integer totalQuantity;

    /** 可结算金额，最小货币单位 */
    private Long totalAmount;

    private List<CheckoutLineInfo> lines;
}
