package com.kemall.cart.api.dto.cartcheckout;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 结算商品行（值拷贝，与购物车明细解耦）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutLineInfo {

    private Long itemId;

    private Long spuId;

    private Long skuId;

    private String productName;

    private String skuName;

    private String specJson;

    private String mainImage;

    private Integer quantity;

    /** 价格快照，最小货币单位 */
    private Long priceSnapshot;

    private String currency;

    /** 小计 = priceSnapshot × quantity */
    private Long subtotal;
}
