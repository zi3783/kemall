package com.kemall.marketing.activity.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 活动规则适用范围类型（activity_scope.scope_type）。
 *
 * <pre>
 * 1 ALL_PRODUCTS 全部商品：target_id = 0，include_flag = 1
 * 2 PRODUCT 商品：target_id > 0
 * 3 CATEGORY 分类：target_id > 0
 * 4 BRAND 品牌：target_id > 0
 * </pre>
 */
public enum ScopeType {

    /** 全部商品 */
    ALL_PRODUCTS(1),

    /** 商品 */
    PRODUCT(2),

    /** 分类 */
    CATEGORY(3),

    /** 品牌 */
    BRAND(4),
    ;

    private final int code;

    ScopeType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isAllProducts() {
        return this == ALL_PRODUCTS;
    }

    public static ScopeType fromCode(Integer code) {
        if (code != null) {
            for (ScopeType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_SCOPE_INVALID,
                Map.of("scopeType", String.valueOf(code)));
    }
}
