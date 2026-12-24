package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 优惠券领取方式（user_coupon.receive_type）。
 *
 * <pre>
 * 1 USER_CLAIM 主动领取
 * 2 SHOP_GIFT 商家赠送
 * 3 PLATFORM_GIFT 平台赠送
 * 4 ORDER_REWARD 订单返券
 * 5 SYSTEM_GRANT 系统发放
 * </pre>
 */
public enum ReceiveType {

    /** 主动领取 */
    USER_CLAIM(1),

    /** 商家赠送 */
    SHOP_GIFT(2),

    /** 平台赠送 */
    PLATFORM_GIFT(3),

    /** 订单返券 */
    ORDER_REWARD(4),

    /** 系统发放 */
    SYSTEM_GRANT(5),
    ;

    private final int code;

    ReceiveType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static ReceiveType fromCode(Integer code) {
        if (code != null) {
            for (ReceiveType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_TYPE_INVALID,
                Map.of("receiveType", String.valueOf(code)));
    }
}
